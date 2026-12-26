package proxy

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"log"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"gemini-router/pool"
)

func TestProxyRetryAndFallback(t *testing.T) {
	tmpDir := t.TempDir()
	keysFile := filepath.Join(tmpDir, "keys.txt")
	proxiesFile := filepath.Join(tmpDir, "proxies.txt")

	_ = os.WriteFile(keysFile, []byte("key1\nkey2\nkey3\n"), 0600)
	_ = os.WriteFile(proxiesFile, []byte(""), 0600)

	p, err := pool.NewPool(keysFile, proxiesFile)
	if err != nil {
		t.Fatalf("failed to create pool: %v", err)
	}

	handler := NewHandler(p)

	t.Run("retry 502 503 504 without banning key", func(t *testing.T) {
		var attemptCount int32
		server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			count := atomic.AddInt32(&attemptCount, 1)
			if count == 1 {
				w.WriteHeader(http.StatusBadGateway) // 502
				return
			}
			if count == 2 {
				w.WriteHeader(http.StatusGatewayTimeout) // 504
				return
			}
			w.WriteHeader(http.StatusOK)
		}))
		defer server.Close()

		for _, s := range p.SnapshotSlots() {
			s.Client = server.Client()
		}

		resp, slot, release, err := handler.doWithRetry(context.Background(), "test-model", func(s *pool.Slot) (*http.Request, error) {
			return http.NewRequest("GET", server.URL, nil)
		})
		if err != nil {
			t.Fatalf("expected success, got err: %v", err)
		}
		defer release()
		defer resp.Body.Close()

		if resp.StatusCode != http.StatusOK {
			t.Errorf("expected status 200, got %d", resp.StatusCode)
		}
		if atomic.LoadInt32(&attemptCount) != 3 {
			t.Errorf("expected 3 attempts, got %d", attemptCount)
		}

		stats := p.Stats()
		if stats.DeadKeys > 0 {
			t.Errorf("expected 0 dead/cooldown keys, got dead=%d cooldown=%d", stats.DeadKeys, stats.CooldownKeys)
		}
		_ = slot
	})

	t.Run("horizontal fallback top tier hydrogen -> helium on 503", func(t *testing.T) {
		var requestURLs []string
		server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			requestURLs = append(requestURLs, r.URL.Path)
			if strings.Contains(r.URL.Path, ModelHydrogen) {
				w.WriteHeader(http.StatusServiceUnavailable) // 503
				return
			}
			w.WriteHeader(http.StatusOK)
		}))
		defer server.Close()

		for _, s := range p.SnapshotSlots() {
			s.Client = server.Client()
		}

		origURL := server.URL + "/v1beta/models/gemini-4-hydrogen:generateContent"
		resp, _, release, err := handler.doWithRetry(context.Background(), "gemini-4-hydrogen", func(s *pool.Slot) (*http.Request, error) {
			return http.NewRequest("POST", origURL, nil)
		})
		if err != nil {
			t.Fatalf("expected success, got err: %v", err)
		}
		defer release()
		defer resp.Body.Close()

		if resp.StatusCode != http.StatusOK {
			t.Fatalf("expected status 200, got %d", resp.StatusCode)
		}
		if len(requestURLs) != 2 {
			t.Fatalf("expected 2 attempts (hydrogen 503 -> helium 200), got %d: %v", len(requestURLs), requestURLs)
		}
		if requestURLs[0] != "/v1beta/models/gemini-4-hydrogen:generateContent" {
			t.Errorf("attempt 1 path mismatch: %s", requestURLs[0])
		}
		if requestURLs[1] != "/v1beta/models/gemini-helium:generateContent" {
			t.Errorf("attempt 2 path expected horizontal neighbor gemini-helium, got %s", requestURLs[1])
		}
	})

	t.Run("horizontal fallback mid tier 3.8-flash -> 3.6-flash on 503 streaming", func(t *testing.T) {
		var requestURLs []string
		server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			requestURLs = append(requestURLs, r.URL.Path)
			if strings.Contains(r.URL.Path, ModelFlash38) {
				w.WriteHeader(http.StatusServiceUnavailable) // 503
				return
			}
			w.WriteHeader(http.StatusOK)
		}))
		defer server.Close()

		for _, s := range p.SnapshotSlots() {
			s.Client = server.Client()
		}

		origURL := server.URL + "/v1beta/models/gemini-3.8-flash:streamGenerateContent"
		resp, _, release, err := handler.doWithRetry(context.Background(), "gemini-3.8-flash", func(s *pool.Slot) (*http.Request, error) {
			return http.NewRequest("POST", origURL, nil)
		})
		if err != nil {
			t.Fatalf("expected success, got err: %v", err)
		}
		defer release()
		defer resp.Body.Close()

		if resp.StatusCode != http.StatusOK {
			t.Fatalf("expected status 200, got %d", resp.StatusCode)
		}
		if len(requestURLs) != 2 {
			t.Fatalf("expected 2 attempts (3.8-flash 503 -> 3.6-flash 200), got %d: %v", len(requestURLs), requestURLs)
		}
		if requestURLs[0] != "/v1beta/models/gemini-3.8-flash:streamGenerateContent" {
			t.Errorf("attempt 1 path mismatch: %s", requestURLs[0])
		}
		if requestURLs[1] != "/v1beta/models/gemini-3.6-flash:streamGenerateContent" {
			t.Errorf("attempt 2 path expected horizontal neighbor gemini-3.6-flash, got %s", requestURLs[1])
		}
	})
}

func TestDoWithRetryClearsLastErrorOn2xx(t *testing.T) {
	tmpDir := t.TempDir()
	keysFile := filepath.Join(tmpDir, "keys.txt")
	proxiesFile := filepath.Join(tmpDir, "proxies.txt")
	_ = os.WriteFile(keysFile, []byte("key1\n"), 0600)
	_ = os.WriteFile(proxiesFile, []byte(""), 0600)

	p, err := pool.NewPool(keysFile, proxiesFile)
	if err != nil {
		t.Fatalf("failed to create pool: %v", err)
	}

	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
	}))
	defer server.Close()

	slots := p.SnapshotSlots()
	slots[0].Client = server.Client()
	slots[0].LastError = "previous transient error"

	handler := NewHandler(p)
	resp, slot, release, err := handler.doWithRetry(context.Background(), "gemini-3.6-flash", func(s *pool.Slot) (*http.Request, error) {
		return http.NewRequest(http.MethodPost, server.URL, nil)
	})
	if err != nil {
		t.Fatalf("expected success, got err: %v", err)
	}
	resp.Body.Close()
	release()

	if slot.LastError != "" {
		t.Fatalf("expected LastError to be cleared on 2xx, got %q", slot.LastError)
	}
}

func TestParallelSalvoRotation429TimeoutAndSamePromptFanout(t *testing.T) {
	var keyLines strings.Builder
	for i := 0; i < 14; i++ {
		fmt.Fprintf(&keyLines, "AIzaSySalvoKey%010d\n", i)
	}
	p := newTestPool(t, keyLines.String())
	handler := NewHandler(p)
	handler.AttemptHeaderTimeout = 80 * time.Millisecond

	var leakedEffortHeader atomic.Bool
	var distinctKeys sync.Map

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("X-Reasoning-Effort") != "" || r.Header.Get("X-Thinking-Level") != "" {
			leakedEffortHeader.Store(true)
		}
		key := r.Header.Get("x-goog-api-key")
		distinctKeys.Store(key, true)
		switch {
		case strings.HasSuffix(key, "00"):
			// Simulate wedged upstream awaiting response headers -> triggers AttemptHeaderTimeout rotation.
			select {
			case <-r.Context().Done():
				return
			case <-time.After(500 * time.Millisecond):
				return
			}
		case strings.HasSuffix(key, "01"):
			w.Header().Set("Retry-After", "5")
			w.WriteHeader(http.StatusTooManyRequests)
			_, _ = io.WriteString(w, `{"error":{"status":"RESOURCE_EXHAUSTED","message":"RPM exceeded"}}`)
			return
		case strings.HasSuffix(key, "02"):
			w.WriteHeader(http.StatusServiceUnavailable)
			_, _ = io.WriteString(w, `{"error":{"status":"UNAVAILABLE"}}`)
			return
		}
		// Hold briefly so concurrent identical Turn-1 requests overlap in flight.
		time.Sleep(25 * time.Millisecond)
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"thought","thought":true},{"text":"{\"ok.txt\":\"ok\"}"}]},"finishReason":"STOP"}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	const salvo = 8
	var wg sync.WaitGroup
	errs := make(chan error, salvo)
	body := `{"systemInstruction":{"parts":[{"text":"worker"}]},"contents":[{"role":"user","parts":[{"text":"identical prompt"}]}]}`

	for i := 0; i < salvo; i++ {
		wg.Add(1)
		go func(idx int) {
			defer wg.Done()
			ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			defer cancel()

			resp, _, cleanup, err := handler.doWithRetry(ctx, "gemini-hydrogen", func(s *pool.Slot) (*http.Request, error) {
				req, err := http.NewRequestWithContext(ctx, http.MethodPost, srv.URL+"/v1beta/models/gemini-4-hydrogen:generateContent", bytes.NewReader([]byte(body)))
				if err != nil {
					return nil, err
				}
				req.Header.Set("Content-Type", "application/json")
				req.Header.Set("X-Reasoning-Effort", "high")
				req.Header.Set("x-goog-api-key", s.Key)
				return req, nil
			})
			if err != nil {
				errs <- fmt.Errorf("req %d failed: %w", idx, err)
				return
			}
			_, _ = io.ReadAll(resp.Body)
			resp.Body.Close()
			cleanup()
			if resp.StatusCode != http.StatusOK {
				errs <- fmt.Errorf("req %d status=%d", idx, resp.StatusCode)
			}
		}(i)
	}
	wg.Wait()
	close(errs)

	for err := range errs {
		t.Fatal(err)
	}
	if leakedEffortHeader.Load() {
		t.Fatalf("internal X-Reasoning-Effort header leaked upstream")
	}

	usedCount := 0
	distinctKeys.Range(func(_, _ any) bool {
		usedCount++
		return true
	})
	if usedCount < salvo {
		t.Fatalf("expected parallel salvo to fan out across >= %d keys, used only %d", salvo, usedCount)
	}

	st := p.Stats()
	if st.CooldownKeys < 3 {
		t.Fatalf("expected timed-out, 429, and 503 keys to be in cooldown, got cooldown_keys=%d", st.CooldownKeys)
	}
}

func TestParallelStatelessProxyRequestsDistributeAcrossAllKeys(t *testing.T) {
	const numKeys = 6
	const numRequests = 24
	var keyLines strings.Builder
	for i := 0; i < numKeys; i++ {
		fmt.Fprintf(&keyLines, "AIzaSyStatelessKey%08d\n", i)
	}
	p := newTestPool(t, keyLines.String())
	handler := NewHandler(p)

	var hitsMu sync.Mutex
	hitsByKey := make(map[string]int, numKeys)

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		key := r.Header.Get("x-goog-api-key")
		hitsMu.Lock()
		hitsByKey[key]++
		hitsMu.Unlock()
		// Overlap requests in flight to prove no slot-busy serialization occurs.
		time.Sleep(30 * time.Millisecond)
		w.Header().Set("Content-Type", "application/json")
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"ok"}]},"finishReason":"STOP"}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	body := `{"contents":[{"role":"user","parts":[{"text":"same conversation prompt"}]},{"role":"model","parts":[{"text":"reply"}]},{"role":"user","parts":[{"text":"follow up"}]}]}`
	startBarrier := make(chan struct{})
	var wg sync.WaitGroup
	errs := make(chan error, numRequests)

	for i := 0; i < numRequests; i++ {
		wg.Add(1)
		go func(idx int) {
			defer wg.Done()
			<-startBarrier
			ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			defer cancel()

			resp, _, cleanup, err := handler.doWithRetry(ctx, "gemini-3.5-flash-lite", func(s *pool.Slot) (*http.Request, error) {
				req, err := http.NewRequestWithContext(ctx, http.MethodPost, srv.URL+"/v1beta/models/gemini-3.5-flash-lite:generateContent", bytes.NewReader([]byte(body)))
				if err != nil {
					return nil, err
				}
				req.Header.Set("Content-Type", "application/json")
				req.Header.Set("X-Session-Id", "same-session-must-not-pin")
				req.Header.Set("x-goog-api-key", s.Key)
				return req, nil
			})
			if err != nil {
				errs <- fmt.Errorf("req %d: %w", idx, err)
				return
			}
			_, _ = io.ReadAll(resp.Body)
			resp.Body.Close()
			cleanup()
		}(i)
	}

	close(startBarrier)
	wg.Wait()
	close(errs)

	for err := range errs {
		t.Fatal(err)
	}

	if len(hitsByKey) != numKeys {
		t.Fatalf("expected all %d keys to be used evenly, used %d (%v)", numKeys, len(hitsByKey), hitsByKey)
	}
	wantPerKey := numRequests / numKeys
	for k, count := range hitsByKey {
		if count != wantPerKey {
			t.Fatalf("expected key %s to handle %d requests, got %d", k, wantPerKey, count)
		}
	}

	st := p.Stats()
	if st.FreeKeys != numKeys || st.LiveKeys != numKeys {
		t.Fatalf("expected all %d keys to remain alive/free with zero busy status, got %+v", numKeys, st)
	}
}

func TestHydrogenAliasAndClientCancelDoesNotBanSlot(t *testing.T) {
	base, eff := ParseModelAndEffort("gemini-hydrogen-high")
	if base != ModelHydrogen || eff != "high" {
		t.Fatalf("ParseModelAndEffort(gemini-hydrogen-high) = (%q, %q), want (%q, high)", base, eff, ModelHydrogen)
	}
	if basePlain, effPlain := ParseModelAndEffort("gemini-hydrogen"); basePlain != ModelHydrogen || effPlain != "" {
		t.Fatalf("ParseModelAndEffort(gemini-hydrogen) = (%q, %q)", basePlain, effPlain)
	}

	p := newTestPool(t, "AIzaSyStallKey0000001\nAIzaSyFreshKey0000002\n")
	h := NewHandler(p)

	started := make(chan struct{})
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("X-Test-Block") == "1" {
			select {
			case <-started:
			default:
				close(started)
			}
			<-r.Context().Done()
			return
		}
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	reqCtx, cancel := context.WithCancel(context.Background())
	go func() {
		<-started
		time.Sleep(30 * time.Millisecond)
		cancel()
	}()

	var canceledSlotIdx int = -1
	_, _, _, err := h.doWithRetry(reqCtx, ModelHydrogen, func(s *pool.Slot) (*http.Request, error) {
		canceledSlotIdx = s.Index
		req, err := http.NewRequestWithContext(reqCtx, http.MethodPost, srv.URL+"/v1beta/models/gemini-4-hydrogen:streamGenerateContent?alt=sse", nil)
		if err != nil {
			return nil, err
		}
		req.Header.Set("X-Test-Block", "1")
		return req, nil
	})
	if !errors.Is(err, context.Canceled) {
		t.Fatalf("expected context.Canceled, got %v", err)
	}
	if canceledSlotIdx != 0 {
		t.Fatalf("expected first attempt on slot #0, got #%d", canceledSlotIdx)
	}

	// Client cancel MUST NOT cool down or ban the slot, nor trip ModelBreaker.
	st := p.Stats()
	if st.CooldownKeys != 0 || st.DeadKeys != 0 || st.FreeKeys != 2 {
		t.Fatalf("expected 0 cooling/dead keys after client cancel, got %+v", st)
	}
	if st.Slots[0].Status != "alive" || st.Slots[0].BanKind != "" {
		t.Fatalf("expected slot #0 to stay alive with no ban after client cancel, got %+v", st.Slots[0])
	}
	if mbState := p.ModelBreaker().State(ModelHydrogen); mbState != pool.BreakerClosed {
		t.Fatalf("expected ModelBreaker closed after client cancel, got %s", mbState)
	}

	// Next request still rotates to slot #1 via stateless round-robin without banning slot #0.
	var nextSlotIdx int = -1
	resp, _, cleanup, err := h.doWithRetry(context.Background(), ModelHydrogen, func(s *pool.Slot) (*http.Request, error) {
		nextSlotIdx = s.Index
		return http.NewRequest(http.MethodPost, srv.URL+"/v1beta/models/gemini-4-hydrogen:generateContent", nil)
	})
	if err != nil {
		t.Fatalf("next request after cancel failed: %v", err)
	}
	resp.Body.Close()
	cleanup()
	if nextSlotIdx == canceledSlotIdx {
		t.Fatalf("expected stateless round-robin to rotate away from slot #%d, got #%d", canceledSlotIdx, nextSlotIdx)
	}
}

func TestHorizontalFallbackStrictIsolationTopAndMidTiers(t *testing.T) {
	cases := []struct {
		name           string
		startModel     string
		neighborModel  string
		wantTier       string
		statusCode     int
		retryAfterHdr  string
		upstreamErrMsg string
	}{
		{
			name:           "top_helium_exhausted_503",
			startModel:     ModelHelium,
			neighborModel:  ModelHydrogen,
			wantTier:       "top",
			statusCode:     http.StatusServiceUnavailable,
			upstreamErrMsg: `{"error":{"code":503,"status":"UNAVAILABLE","message":"overloaded"}}`,
		},
		{
			name:           "top_hydrogen_exhausted_429",
			startModel:     ModelHydrogen,
			neighborModel:  ModelHelium,
			wantTier:       "top",
			statusCode:     http.StatusTooManyRequests,
			retryAfterHdr:  "7",
			upstreamErrMsg: `{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","message":"rpm limit"}}`,
		},
		{
			name:           "mid_38_exhausted_503",
			startModel:     ModelFlash38,
			neighborModel:  ModelFlash36,
			wantTier:       "mid",
			statusCode:     http.StatusServiceUnavailable,
			upstreamErrMsg: `{"error":{"code":503,"status":"UNAVAILABLE","message":"mid overloaded"}}`,
		},
		{
			name:           "mid_36_exhausted_429",
			startModel:     ModelFlash36,
			neighborModel:  ModelFlash38,
			wantTier:       "mid",
			statusCode:     http.StatusTooManyRequests,
			retryAfterHdr:  "9",
			upstreamErrMsg: `{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","message":"mid quota"}}`,
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			p := newTestPool(t, "k1\nk2\nk3\nk4\nk5\nk6\n")
			h := NewHandler(p)
			h.TierRetryBackoff = 10 * time.Millisecond

			var seenModels []string
			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				seenModels = append(seenModels, parseModelFromPath(r.URL.Path))
				if tc.retryAfterHdr != "" {
					w.Header().Set("Retry-After", tc.retryAfterHdr)
				}
				w.Header().Set("Content-Type", "application/json")
				w.WriteHeader(tc.statusCode)
				_, _ = io.WriteString(w, tc.upstreamErrMsg)
			}))
			defer srv.Close()

			for _, s := range p.SnapshotSlots() {
				s.Client = srv.Client()
			}
			h.UpstreamBaseURL = srv.URL

			var logBuf bytes.Buffer
			origOut := log.Writer()
			log.SetOutput(&logBuf)
			defer log.SetOutput(origOut)

			req := httptest.NewRequest(http.MethodPost, "/v1beta/models/"+tc.startModel+":generateContent",
				strings.NewReader(`{"contents":[{"parts":[{"text":"ping"}]}]}`))
			rec := httptest.NewRecorder()
			h.ServeNative(rec, req)

			if rec.Code != tc.statusCode {
				t.Fatalf("expected exact status %d passthrough, got %d (body=%s)", tc.statusCode, rec.Code, rec.Body.String())
			}
			if tc.retryAfterHdr != "" && rec.Header().Get("Retry-After") != tc.retryAfterHdr {
				t.Fatalf("expected Retry-After=%q preserved, got %q", tc.retryAfterHdr, rec.Header().Get("Retry-After"))
			}
			if !strings.Contains(rec.Body.String(), tc.upstreamErrMsg) {
				t.Fatalf("expected original error body preserved, got %q", rec.Body.String())
			}

			// Bounded cycling within tier: 4 rounds x 2 models = 8 attempts max (rotating keys & neighbors).
			wantSeq := []string{
				tc.startModel, tc.neighborModel,
				tc.startModel, tc.neighborModel,
				tc.startModel, tc.neighborModel,
				tc.startModel, tc.neighborModel,
			}
			if len(seenModels) != len(wantSeq) {
				t.Fatalf("expected %d bounded attempts (%v), got %d (%v)", len(wantSeq), wantSeq, len(seenModels), seenModels)
			}
			for i, m := range seenModels {
				if m != wantSeq[i] {
					t.Fatalf("attempt %d: model=%q, want %q (all=%v)", i+1, m, wantSeq[i], seenModels)
				}
			}

			logs := logBuf.String()
			if !strings.Contains(logs, "tier="+tc.wantTier) {
				t.Errorf("expected logs to include tier=%s, got:\n%s", tc.wantTier, logs)
			}
			if !strings.Contains(logs, fmt.Sprintf("HTTP %d", tc.statusCode)) {
				t.Errorf("expected logs to include HTTP %d, got:\n%s", tc.statusCode, logs)
			}
			if !strings.Contains(logs, "retrying neighbor "+tc.neighborModel) {
				t.Errorf("expected logs to mention retrying neighbor %s, got:\n%s", tc.neighborModel, logs)
			}
			if !strings.Contains(logs, "tier exhausted, returning error") {
				t.Errorf("expected logs to include 'tier exhausted, returning error', got:\n%s", logs)
			}
		})
	}
}

func TestHorizontalFallbackOn500_502_504_AndTimeout(t *testing.T) {
	t.Run("500_502_504_failover_and_exhaustion", func(t *testing.T) {
		for _, status := range []int{http.StatusInternalServerError, http.StatusBadGateway, http.StatusGatewayTimeout} {
			t.Run(fmt.Sprintf("HTTP_%d_failover_success", status), func(t *testing.T) {
				p := newTestPool(t, "k1\nk2\nk3\n")
				h := NewHandler(p)
				h.TierRetryBackoff = 5 * time.Millisecond

				var seen []string
				srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
					m := parseModelFromPath(r.URL.Path)
					seen = append(seen, m)
					if m == ModelHelium {
						w.WriteHeader(status)
						_, _ = fmt.Fprintf(w, `{"error":{"code":%d,"message":"transient"}}`, status)
						return
					}
					w.Header().Set("Content-Type", "application/json")
					_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"ok from hydrogen"}]},"finishReason":"STOP"}]}`)
				}))
				defer srv.Close()

				for _, s := range p.SnapshotSlots() {
					s.Client = srv.Client()
				}
				h.UpstreamBaseURL = srv.URL

				req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
					strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
				rec := httptest.NewRecorder()
				h.ServeNative(rec, req)

				if rec.Code != http.StatusOK {
					t.Fatalf("expected 200 after horizontal failover on HTTP %d, got %d (%s)", status, rec.Code, rec.Body.String())
				}
				if len(seen) != 2 || seen[0] != ModelHelium || seen[1] != ModelHydrogen {
					t.Fatalf("expected [gemini-helium, gemini-4-hydrogen], got %v", seen)
				}
			})

			t.Run(fmt.Sprintf("HTTP_%d_both_fail_returns_original_code", status), func(t *testing.T) {
				p := newTestPool(t, "k1\nk2\nk3\nk4\n")
				h := NewHandler(p)
				h.TierRetryBackoff = 5 * time.Millisecond

				var seen []string
				srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
					seen = append(seen, parseModelFromPath(r.URL.Path))
					w.WriteHeader(status)
					_, _ = fmt.Fprintf(w, `{"error":{"code":%d,"message":"boom"}}`, status)
				}))
				defer srv.Close()

				for _, s := range p.SnapshotSlots() {
					s.Client = srv.Client()
				}
				h.UpstreamBaseURL = srv.URL

				req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-3.8-flash:generateContent",
					strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
				rec := httptest.NewRecorder()
				h.ServeNative(rec, req)

				if rec.Code != status {
					t.Fatalf("expected status %d passthrough, got %d", status, rec.Code)
				}
				for _, m := range seen {
					if m != ModelFlash38 && m != ModelFlash36 {
						t.Fatalf("mid tier leaked to %q (seen=%v)", m, seen)
					}
				}
			})
		}
	})

	t.Run("timeout_failover_to_neighbor_and_504_when_tier_exhausted", func(t *testing.T) {
		// 1) Timeout on helium -> immediate failover to hydrogen -> 200 OK
		p := newTestPool(t, "k1\nk2\n")
		h := NewHandler(p)
		h.AttemptHeaderTimeout = 60 * time.Millisecond
		h.TierRetryBackoff = 5 * time.Millisecond

		var (
			seenMu sync.Mutex
			seen   []string
		)
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			m := parseModelFromPath(r.URL.Path)
			seenMu.Lock()
			seen = append(seen, m)
			seenMu.Unlock()
			if m == ModelHelium {
				select {
				case <-r.Context().Done():
					return
				case <-time.After(300 * time.Millisecond):
					return
				}
			}
			w.Header().Set("Content-Type", "application/json")
			_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"fast hydrogen"}]},"finishReason":"STOP"}]}`)
		}))
		defer srv.Close()

		for _, s := range p.SnapshotSlots() {
			s.Client = srv.Client()
		}
		h.UpstreamBaseURL = srv.URL

		req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
			strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
		rec := httptest.NewRecorder()
		h.ServeNative(rec, req)

		if rec.Code != http.StatusOK {
			t.Fatalf("expected 200 from hydrogen after helium timeout, got %d (%s)", rec.Code, rec.Body.String())
		}
		seenMu.Lock()
		gotSeen := append([]string(nil), seen...)
		seenMu.Unlock()
		if len(gotSeen) != 2 || gotSeen[0] != ModelHelium || gotSeen[1] != ModelHydrogen {
			t.Fatalf("expected [gemini-helium, gemini-4-hydrogen], got %v", gotSeen)
		}

		// 2) Both helium and hydrogen time out -> HTTP 504, never drops to mid tier
		p2 := newTestPool(t, "k1\n")
		h2 := NewHandler(p2)
		h2.AttemptHeaderTimeout = 50 * time.Millisecond
		h2.TierRetryBackoff = 5 * time.Millisecond

		var (
			seen2Mu sync.Mutex
			seen2   []string
		)
		srv2 := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			seen2Mu.Lock()
			seen2 = append(seen2, parseModelFromPath(r.URL.Path))
			seen2Mu.Unlock()
			select {
			case <-r.Context().Done():
				return
			case <-time.After(300 * time.Millisecond):
				return
			}
		}))
		defer srv2.Close()

		for _, s := range p2.SnapshotSlots() {
			s.Client = srv2.Client()
		}
		h2.UpstreamBaseURL = srv2.URL

		req2 := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
			strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
		rec2 := httptest.NewRecorder()
		h2.ServeNative(rec2, req2)

		if rec2.Code != http.StatusGatewayTimeout {
			t.Fatalf("expected HTTP 504 when all models in tier time out, got %d (%s)", rec2.Code, rec2.Body.String())
		}
		seen2Mu.Lock()
		gotSeen2 := append([]string(nil), seen2...)
		seen2Mu.Unlock()
		if len(gotSeen2) != 2 || gotSeen2[0] != ModelHelium || gotSeen2[1] != ModelHydrogen {
			t.Fatalf("expected strictly [gemini-helium, gemini-4-hydrogen] on 1-key pool, got %v", gotSeen2)
		}
	})
}

func TestHorizontalFallbackStreamingNativeAndOpenAI(t *testing.T) {
	t.Run("native_sse_http_503_failover_and_exhaustion", func(t *testing.T) {
		p := newTestPool(t, "k1\nk2\nk3\nk4\n")
		h := NewHandler(p)
		h.TierRetryBackoff = 5 * time.Millisecond

		var seen []string
		failBoth := false
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			m := parseModelFromPath(r.URL.Path)
			seen = append(seen, m)
			if failBoth || m == ModelHelium {
				w.Header().Set("Content-Type", "application/json")
				w.WriteHeader(http.StatusServiceUnavailable)
				_, _ = io.WriteString(w, `{"error":{"code":503,"status":"UNAVAILABLE","message":"stream 503"}}`)
				return
			}
			w.Header().Set("Content-Type", "text/event-stream")
			_, _ = io.WriteString(w, "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"stream-ok-hydrogen\"}]},\"finishReason\":\"STOP\"}]}\n\n")
		}))
		defer srv.Close()

		for _, s := range p.SnapshotSlots() {
			s.Client = srv.Client()
		}
		h.UpstreamBaseURL = srv.URL

		// Failover helium -> hydrogen works for SSE stream
		req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:streamGenerateContent?alt=sse",
			strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
		rec := httptest.NewRecorder()
		h.ServeNative(rec, req)

		if rec.Code != http.StatusOK {
			t.Fatalf("expected 200 SSE after failover, got %d (%s)", rec.Code, rec.Body.String())
		}
		if !strings.Contains(rec.Body.String(), "stream-ok-hydrogen") {
			t.Fatalf("expected SSE body from hydrogen, got %q", rec.Body.String())
		}
		if len(seen) != 2 || seen[0] != ModelHelium || seen[1] != ModelHydrogen {
			t.Fatalf("unexpected models: %v", seen)
		}

		// Both top models fail -> returns HTTP 503 cleanly (not 200 SSE)
		p.ResetBans()
		seen = nil
		failBoth = true
		req2 := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:streamGenerateContent?alt=sse",
			strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
		rec2 := httptest.NewRecorder()
		h.ServeNative(rec2, req2)

		if rec2.Code != http.StatusServiceUnavailable {
			t.Fatalf("expected HTTP 503 when streaming top tier exhausted, got %d (%s)", rec2.Code, rec2.Body.String())
		}
		for _, m := range seen {
			if m != ModelHelium && m != ModelHydrogen {
				t.Fatalf("streaming top tier leaked to %q (seen=%v)", m, seen)
			}
		}
	})

	t.Run("openai_sse_inband_503_failover_and_exhaustion", func(t *testing.T) {
		p := newTestPool(t, "k1\nk2\nk3\nk4\n")
		h := NewHandler(p)
		h.TierRetryBackoff = 5 * time.Millisecond

		var seen []string
		failBoth := false
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			m := parseModelFromPath(r.URL.Path)
			seen = append(seen, m)
			w.Header().Set("Content-Type", "text/event-stream")
			if failBoth || m == ModelFlash38 {
				// Simulate Google HTTP 200 SSE whose very first frame is an in-band 503 error.
				_, _ = io.WriteString(w, "data: {\"error\":{\"code\":503,\"status\":\"UNAVAILABLE\",\"message\":\"in-band 503\"}}\n\n")
				return
			}
			_, _ = io.WriteString(w, "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"hello from 3.6\"}]},\"finishReason\":\"STOP\"}]}\n\n")
		}))
		defer srv.Close()

		for _, s := range p.SnapshotSlots() {
			s.Client = srv.Client()
		}
		h.UpstreamBaseURL = srv.URL

		req := httptest.NewRequest(http.MethodPost, "/v1/chat/completions",
			strings.NewReader(`{"model":"gemini-3.8-flash","stream":true,"messages":[{"role":"user","content":"hi"}]}`))
		req.Header.Set("Content-Type", "application/json")
		rec := httptest.NewRecorder()
		h.ServeChatCompletions(rec, req)

		if rec.Code != http.StatusOK {
			t.Fatalf("expected 200 OpenAI SSE after in-band 503 failover, got %d (%s)", rec.Code, rec.Body.String())
		}
		body := rec.Body.String()
		if !strings.Contains(body, "hello from 3.6") || !strings.Contains(body, `"model":"gemini-3.6-flash"`) || !strings.Contains(body, "data: [DONE]") {
			t.Fatalf("unexpected OpenAI SSE output: %s", body)
		}
		if len(seen) != 2 || seen[0] != ModelFlash38 || seen[1] != ModelFlash36 {
			t.Fatalf("expected [gemini-3.8-flash, gemini-3.6-flash], got %v", seen)
		}

		// Both 3.8 and 3.6 emit initial in-band 503 -> OpenAI client receives HTTP 503 JSON error (never 200 SSE)
		p.ResetBans()
		seen = nil
		failBoth = true
		req2 := httptest.NewRequest(http.MethodPost, "/v1/chat/completions",
			strings.NewReader(`{"model":"gemini-3.8-flash","stream":true,"messages":[{"role":"user","content":"hi"}]}`))
		req2.Header.Set("Content-Type", "application/json")
		rec2 := httptest.NewRecorder()
		h.ServeChatCompletions(rec2, req2)

		if rec2.Code != http.StatusServiceUnavailable {
			t.Fatalf("expected HTTP 503 when both mid-tier models return in-band 503, got %d (%s)", rec2.Code, rec2.Body.String())
		}
		for _, m := range seen {
			if m != ModelFlash38 && m != ModelFlash36 {
				t.Fatalf("mid tier leaked to %q (seen=%v)", m, seen)
			}
		}
	})
}

func TestSingleKeyPoolHorizontalFailoverAndNoInfiniteLoop(t *testing.T) {
	p := newTestPool(t, "single-key-0001\n")
	h := NewHandler(p)
	h.TierRetryBackoff = 5 * time.Millisecond

	var seen []string
	failNeighbor := false
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		m := parseModelFromPath(r.URL.Path)
		seen = append(seen, m)
		if m == ModelHelium || failNeighbor {
			w.WriteHeader(http.StatusServiceUnavailable)
			_, _ = io.WriteString(w, `{"error":{"code":503,"status":"UNAVAILABLE"}}`)
			return
		}
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}
	h.UpstreamBaseURL = srv.URL

	// Single key: helium 503 must NOT block hydrogen on that same key.
	req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
		strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
	rec := httptest.NewRecorder()
	h.ServeNative(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("expected 200 from hydrogen on single-key pool, got %d (%s)", rec.Code, rec.Body.String())
	}
	if len(seen) != 2 || seen[0] != ModelHelium || seen[1] != ModelHydrogen {
		t.Fatalf("expected [gemini-helium, gemini-4-hydrogen], got %v", seen)
	}

	// Single key: when BOTH helium and hydrogen fail 503, stops immediately after 2 attempts (no stall).
	p.ResetBans()
	seen = nil
	failNeighbor = true
	start := time.Now()
	req2 := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
		strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
	rec2 := httptest.NewRecorder()
	h.ServeNative(rec2, req2)
	elapsed := time.Since(start)

	if rec2.Code != http.StatusServiceUnavailable {
		t.Fatalf("expected HTTP 503, got %d", rec2.Code)
	}
	if len(seen) != 2 {
		t.Fatalf("expected exactly 2 attempts on 1-key pool, got %d (%v)", len(seen), seen)
	}
	if elapsed > 2*time.Second {
		t.Fatalf("expected fast fail without waiting for 7s cooldown, took %v", elapsed)
	}
}

func TestBreakerOpenSkipsWithinTierAndNeverDowngrades(t *testing.T) {
	p := newTestPool(t, "k1\nk2\nk3\n")
	h := NewHandler(p)
	mb := p.ModelBreaker()

	// Trip breaker for gemini-helium only.
	mb.RecordModelFailure(ModelHelium, 0, true)

	var seen []string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		seen = append(seen, parseModelFromPath(r.URL.Path))
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}
	h.UpstreamBaseURL = srv.URL

	req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
		strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
	rec := httptest.NewRecorder()
	h.ServeNative(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("expected 200 via hydrogen when helium breaker open, got %d", rec.Code)
	}
	if len(seen) != 1 || seen[0] != ModelHydrogen {
		t.Fatalf("expected direct skip to [gemini-4-hydrogen], got %v", seen)
	}

	// Now trip breaker for gemini-4-hydrogen too -> MUST return 503, NEVER touch mid-tier!
	mb.RecordModelFailure(ModelHydrogen, 0, true)
	seen = nil

	req2 := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:generateContent",
		strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
	rec2 := httptest.NewRecorder()
	h.ServeNative(rec2, req2)

	if rec2.Code != http.StatusServiceUnavailable {
		t.Fatalf("expected HTTP 503 when entire top tier is circuit-broken, got %d (%s)", rec2.Code, rec2.Body.String())
	}
	if len(seen) != 0 {
		t.Fatalf("expected 0 upstream calls when entire tier is circuit-broken (must not leak to mid tier), got %v", seen)
	}

	// Verify TierExhaustedError is typed when calling doWithRetry directly.
	_, _, _, err := h.doWithRetry(context.Background(), ModelHelium, func(s *pool.Slot) (*http.Request, error) {
		return http.NewRequest(http.MethodPost, srv.URL+"/v1beta/models/gemini-helium:generateContent", nil)
	})
	var tierErr *TierExhaustedError
	if !errors.As(err, &tierErr) || tierErr.Status != http.StatusServiceUnavailable {
		t.Fatalf("expected TierExhaustedError(503), got %v", err)
	}
}

func Test503BackoffScheduleAndImmediateCancelAbort(t *testing.T) {
	p := newTestPool(t, "k1\nk2\nk3\nk4\nk5\nk6\nk7\nk8\n")
	h := NewHandler(p)

	// Verify 503 exponential jittered backoff schedule: ~1.5s -> ~3s -> ~5s (±20%).
	expectedBases := []time.Duration{
		1500 * time.Millisecond,
		3000 * time.Millisecond,
		5000 * time.Millisecond,
		5000 * time.Millisecond,
	}
	for i, base := range expectedBases {
		round := i + 1
		minDur := time.Duration(float64(base) * 0.8)
		maxDur := time.Duration(float64(base) * 1.2)
		for sample := 0; sample < 20; sample++ {
			got := h.retryBackoffDuration(round, http.StatusServiceUnavailable)
			if got < minDur || got > maxDur {
				t.Fatalf("round %d: 503 backoff %v outside [%v, %v]", round, got, minDur, maxDur)
			}
		}
	}

	// Verify backoff wait exits immediately on client ctx.Done() without banning extra slots.
	h.TierRetryBackoff = 5 * time.Second
	var hits atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		hits.Add(1)
		w.WriteHeader(http.StatusServiceUnavailable)
		_, _ = io.WriteString(w, `{"error":{"code":503,"status":"UNAVAILABLE"}}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	ctx, cancel := context.WithCancel(context.Background())
	go func() {
		// Wait until round 1 (2 models) completes and enters the 5s backoff before round 2.
		for hits.Load() < 2 {
			time.Sleep(5 * time.Millisecond)
		}
		time.Sleep(30 * time.Millisecond)
		cancel()
	}()

	start := time.Now()
	_, _, _, err := h.doWithRetry(ctx, ModelFlash38, func(s *pool.Slot) (*http.Request, error) {
		return http.NewRequestWithContext(ctx, http.MethodPost, srv.URL+"/v1beta/models/gemini-3.8-flash:generateContent", nil)
	})
	elapsed := time.Since(start)

	if !errors.Is(err, context.Canceled) {
		t.Fatalf("expected context.Canceled during backoff, got %v", err)
	}
	if elapsed > 1*time.Second {
		t.Fatalf("expected backoff to abort immediately on client cancel, took %v", elapsed)
	}
	if gotHits := hits.Load(); gotHits != 2 {
		t.Fatalf("expected exactly 2 attempts (round 1) before cancel aborted backoff, got %d", gotHits)
	}
}

func Test503RotatesDistinctKeysAndNeighborsWithoutTrippingTierOnShortBurst(t *testing.T) {
	var keyLines strings.Builder
	for i := 0; i < 12; i++ {
		fmt.Fprintf(&keyLines, "AIzaSyBurstKey%08d\n", i)
	}
	p := newTestPool(t, keyLines.String())
	h := NewHandler(p)
	h.TierRetryBackoff = 5 * time.Millisecond

	type attemptRec struct {
		model string
		key   string
	}
	var (
		mu       sync.Mutex
		attempts []attemptRec
	)
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		mu.Lock()
		n := len(attempts) + 1
		attempts = append(attempts, attemptRec{
			model: parseModelFromPath(r.URL.Path),
			key:   r.Header.Get("x-goog-api-key"),
		})
		mu.Unlock()
		// Fail first 5 attempts with 503 (3 on 3.8-flash, 2 on 3.6-flash), succeed on 6th!
		if n <= 5 {
			w.WriteHeader(http.StatusServiceUnavailable)
			_, _ = io.WriteString(w, `{"error":{"code":503,"status":"UNAVAILABLE"}}`)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"survived-503-wave"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}
	h.UpstreamBaseURL = srv.URL

	req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-3.8-flash:generateContent",
		strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
	rec := httptest.NewRecorder()
	h.ServeNative(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("expected 200 OK after 5-attempt 503 wave across 3 rounds, got %d (%s)", rec.Code, rec.Body.String())
	}

	mu.Lock()
	got := append([]attemptRec(nil), attempts...)
	mu.Unlock()

	if len(got) != 6 {
		t.Fatalf("expected 6 attempts, got %d: %+v", len(got), got)
	}
	seenKeys := make(map[string]bool)
	for i, a := range got {
		if a.model != ModelFlash38 && a.model != ModelFlash36 {
			t.Fatalf("attempt %d: mid tier leaked to %q", i+1, a.model)
		}
		if seenKeys[a.key] {
			t.Fatalf("attempt %d: reused key %q during 503 rotation (all=%+v)", i+1, a.key, got)
		}
		seenKeys[a.key] = true
	}
	// Short 503 burst must NOT open ModelBreaker for either mid-tier model.
	if st := p.ModelBreaker().State(ModelFlash38); st != pool.BreakerClosed {
		t.Fatalf("expected gemini-3.8-flash breaker closed after 3 503s, got %s", st)
	}
	if st := p.ModelBreaker().State(ModelFlash36); st != pool.BreakerClosed {
		t.Fatalf("expected gemini-3.6-flash breaker closed after success, got %s", st)
	}
}

func TestSoftOpenBreakerDoesNotLockOutWholeTierWhenFreshKeysExist(t *testing.T) {
	p := newTestPool(t, "k1\nk2\nk3\nk4\nk5\nk6\n")
	h := NewHandler(p)
	mb := p.ModelBreaker()

	// Soft-open BOTH mid-tier models via 503 storm (immediate=false).
	for i := 0; i < 10; i++ {
		mb.RecordModelFailure(ModelFlash38, i, false)
		mb.RecordModelFailure(ModelFlash36, i, false)
	}
	if mb.State(ModelFlash38) != pool.BreakerCooling || mb.State(ModelFlash36) != pool.BreakerCooling {
		t.Fatalf("expected both mid-tier models in soft cooling state")
	}

	var seen []string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		m := parseModelFromPath(r.URL.Path)
		seen = append(seen, m)
		if m == ModelFlash38 {
			w.WriteHeader(http.StatusServiceUnavailable)
			_, _ = io.WriteString(w, `{"error":{"code":503,"status":"UNAVAILABLE"}}`)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"recovered-neighbor"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}
	h.UpstreamBaseURL = srv.URL

	// Because fresh keys exist and both breakers are soft-open (503, not 404),
	// router must probe within the tier instead of failing locally with 0 attempts.
	req := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-3.8-flash:generateContent",
		strings.NewReader(`{"contents":[{"parts":[{"text":"hi"}]}]}`))
	rec := httptest.NewRecorder()
	h.ServeNative(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("expected 200 OK from soft-bypass probe on neighbor, got %d (%s)", rec.Code, rec.Body.String())
	}
	if len(seen) != 2 || seen[0] != ModelFlash38 || seen[1] != ModelFlash36 {
		t.Fatalf("expected strict mid-tier soft-bypass [gemini-3.8-flash, gemini-3.6-flash], got %v", seen)
	}
	// Successful probe immediately heals the breaker for gemini-3.6-flash.
	if st := mb.State(ModelFlash36); st != pool.BreakerClosed {
		t.Fatalf("expected gemini-3.6-flash breaker to close after successful probe, got %s", st)
	}
}

func TestHalfOpenProbeClientCancelDoesNotDeadlockBreaker(t *testing.T) {
	p := newTestPool(t, "k1\nk2\nk3\n")
	h := NewHandler(p)
	mb := p.ModelBreaker()

	var clockMu sync.Mutex
	now := time.Date(2026, 12, 26, 18, 0, 0, 0, time.UTC)
	mb.SetNowFunc(func() time.Time {
		clockMu.Lock()
		defer clockMu.Unlock()
		return now
	})
	defer mb.SetNowFunc(nil)

	// Hard-open BOTH top-tier models (immediate=true, cannot soft-bypass), then advance clock
	// past the 10s cooldown so ModelHelium enters true BreakerHalfOpen via AllowProbe.
	mb.RecordModelFailure(ModelHelium, 0, true)
	mb.RecordModelFailure(ModelHydrogen, 0, true)
	if mb.CanAllow(ModelHelium) {
		t.Fatalf("expected %s denied while cooling", ModelHelium)
	}

	clockMu.Lock()
	now = now.Add(10 * time.Second)
	clockMu.Unlock()

	if mb.State(ModelHelium) != pool.BreakerHalfOpen || !mb.CanAllow(ModelHelium) {
		t.Fatalf("expected %s ready for half-open probe after 10s cooldown", ModelHelium)
	}

	started := make(chan struct{})
	var callNum atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if callNum.Add(1) == 1 {
			close(started)
			<-r.Context().Done()
			return
		}
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"recovered-after-cancel"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	// Request #1 is admitted as the half-open probe; client cancels it mid-flight!
	ctx1, cancel1 := context.WithCancel(context.Background())
	go func() {
		<-started
		// While probe is in flight, concurrent probes must be blocked.
		if mb.CanAllow(ModelHelium) {
			t.Errorf("expected CanAllow=false while half-open probe is in flight")
		}
		cancel1()
	}()
	_, _, _, err := h.doWithRetry(ctx1, ModelHelium, func(s *pool.Slot) (*http.Request, error) {
		return http.NewRequestWithContext(ctx1, http.MethodPost, srv.URL+"/v1beta/models/"+ModelHelium+":generateContent", nil)
	})
	if !errors.Is(err, context.Canceled) {
		t.Fatalf("expected context.Canceled on half-open probe, got %v", err)
	}

	// Critical regression check: canceled half-open probe MUST release the half-open lock
	// and MUST NOT cool down any key slot.
	if !mb.CanAllow(ModelHelium) {
		t.Fatalf("DEADLOCK: %s stayed stuck in half-open after client canceled probe", ModelHelium)
	}
	if st := p.Stats(); st.CooldownKeys != 0 {
		t.Fatalf("expected 0 cooling keys after client cancel, got %+v", st)
	}

	// Request #2 immediately becomes the next half-open probe, succeeds, and closes the breaker.
	resp, _, cleanup, err := h.doWithRetry(context.Background(), ModelHelium, func(s *pool.Slot) (*http.Request, error) {
		return http.NewRequest(http.MethodPost, srv.URL+"/v1beta/models/"+ModelHelium+":generateContent", nil)
	})
	if err != nil {
		t.Fatalf("expected request 2 to succeed after canceled half-open probe, got %v", err)
	}
	resp.Body.Close()
	cleanup()
	if mb.State(ModelHelium) != pool.BreakerClosed {
		t.Fatalf("expected breaker closed after request 2 succeeded, got %s", mb.State(ModelHelium))
	}
}

func TestConcurrentClientCancelsAnd503StormNoRaceNoFalseBans(t *testing.T) {
	var keyLines strings.Builder
	for i := 0; i < 16; i++ {
		fmt.Fprintf(&keyLines, "AIzaSyRaceKey%09d\n", i)
	}
	p := newTestPool(t, keyLines.String())
	h := NewHandler(p)
	h.TierRetryBackoff = 5 * time.Millisecond

	var reqCounter atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		n := reqCounter.Add(1)
		if r.Header.Get("X-Cancel-Me") == "1" {
			select {
			case <-r.Context().Done():
			case <-time.After(2 * time.Second):
			}
			return
		}
		if n%3 == 0 {
			w.WriteHeader(http.StatusServiceUnavailable)
			_, _ = io.WriteString(w, `{"error":{"code":503,"status":"UNAVAILABLE"}}`)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, `{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}`)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	var wg sync.WaitGroup
	// 12 goroutines that cancel while awaiting upstream headers.
	for i := 0; i < 12; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			ctx, cancel := context.WithTimeout(context.Background(), 20*time.Millisecond)
			defer cancel()
			_, _, _, _ = h.doWithRetry(ctx, ModelHelium, func(s *pool.Slot) (*http.Request, error) {
				req, err := http.NewRequestWithContext(ctx, http.MethodPost, srv.URL+"/v1beta/models/"+ModelHelium+":streamGenerateContent?alt=sse", nil)
				if err != nil {
					return nil, err
				}
				req.Header.Set("X-Cancel-Me", "1")
				return req, nil
			})
		}()
	}
	// 12 normal goroutines hitting occasional 503s concurrently while polling Stats.
	errs := make(chan error, 12)
	for i := 0; i < 12; i++ {
		wg.Add(1)
		go func(id int) {
			defer wg.Done()
			_ = p.Stats()
			resp, _, cleanup, err := h.doWithRetry(context.Background(), ModelFlash38, func(s *pool.Slot) (*http.Request, error) {
				return http.NewRequest(http.MethodPost, srv.URL+"/v1beta/models/"+ModelFlash38+":generateContent", nil)
			})
			if err != nil {
				errs <- fmt.Errorf("worker %d failed: %w", id, err)
				return
			}
			resp.Body.Close()
			cleanup()
			if resp.StatusCode != http.StatusOK {
				errs <- fmt.Errorf("worker %d status=%d", id, resp.StatusCode)
			}
		}(i)
	}
	wg.Wait()
	close(errs)

	for err := range errs {
		t.Fatal(err)
	}
	st := p.Stats()
	if st.DeadKeys != 0 {
		t.Fatalf("expected 0 dead keys, got %+v", st)
	}
	// None of the 12 canceled requests on ModelHelium should have created any cooldown on ModelHelium.
	for _, s := range p.SnapshotSlots() {
		if !p.HasEligibleSlotForModel(ModelHelium, nil, 0) {
			t.Fatalf("expected ModelHelium slots to remain eligible after client cancels (slot #%d)", s.Index)
		}
	}
}

func TestStreamingHeaderTimeout180sAndEnvOverride(t *testing.T) {
	p := newTestPool(t, "k1\n")
	h := NewHandler(p)

	t.Setenv("RESPONSE_HEADER_TIMEOUT", "")
	streamReq := httptest.NewRequest(http.MethodPost, "/v1beta/models/gemini-helium:streamGenerateContent?alt=sse", nil)
	if got := h.headerTimeoutForAttempt(streamReq, ModelHelium, 1); got != 180*time.Second {
		t.Fatalf("default streaming header timeout = %v, want 180s", got)
	}

	t.Setenv("RESPONSE_HEADER_TIMEOUT", "240s")
	if got := h.headerTimeoutForAttempt(streamReq, ModelHelium, 1); got != 240*time.Second {
		t.Fatalf("overridden streaming header timeout = %v, want 240s", got)
	}
}
