package proxy

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"testing"
	"time"

	"gemini-router/pool"
)

func TestFallbackChainsOrder(t *testing.T) {
	tests := []struct {
		start    string
		wantTier string
		want     []string
	}{
		// Top tier (strictly isolated: helium <-> hydrogen)
		{
			start:    ModelHelium,
			wantTier: "top",
			want:     []string{ModelHelium, ModelHydrogen},
		},
		{
			start:    "gemini-helium-high",
			wantTier: "top",
			want:     []string{ModelHelium, ModelHydrogen},
		},
		{
			start:    ModelHydrogen,
			wantTier: "top",
			want:     []string{ModelHydrogen, ModelHelium},
		},
		{
			start:    "gemini-hydrogen",
			wantTier: "top",
			want:     []string{ModelHydrogen, ModelHelium},
		},
		// Mid tier (strictly isolated: 3.8-flash <-> 3.6-flash)
		{
			start:    ModelFlash38,
			wantTier: "mid",
			want:     []string{ModelFlash38, ModelFlash36},
		},
		{
			start:    ModelFlash36,
			wantTier: "mid",
			want:     []string{ModelFlash36, ModelFlash38},
		},
		// Flash3 (isolated)
		{
			start:    ModelFlash3,
			wantTier: "flash3",
			want:     []string{ModelFlash3},
		},
		{
			start:    "gemini-3-flash",
			wantTier: "flash3",
			want:     []string{ModelFlash3},
		},
		// Lite tier (strictly isolated: 3.5-flash-lite <-> 3.1-flash-lite)
		{
			start:    ModelFlashLite35,
			wantTier: "lite",
			want:     []string{ModelFlashLite35, ModelFlashLite31},
		},
		{
			start:    ModelFlashLite31,
			wantTier: "lite",
			want:     []string{ModelFlashLite31, ModelFlashLite35},
		},
		// Gemma tier (strictly isolated: gemma-4-31b-it <-> gemma-4-26b-a4b-it)
		{
			start:    ModelGemma4_31B,
			wantTier: "gemma",
			want:     []string{ModelGemma4_31B, ModelGemma4_26B},
		},
		{
			start:    "gemma-4-31b",
			wantTier: "gemma",
			want:     []string{ModelGemma4_31B, ModelGemma4_26B},
		},
		{
			start:    ModelGemma4_26B,
			wantTier: "gemma",
			want:     []string{ModelGemma4_26B, ModelGemma4_31B},
		},
		{
			start:    "gemma-4-26b",
			wantTier: "gemma",
			want:     []string{ModelGemma4_26B, ModelGemma4_31B},
		},
		// Unknown model stays isolated
		{
			start:    "gemini-2.5-pro",
			wantTier: "isolated",
			want:     []string{"gemini-2.5-pro"},
		},
	}

	for _, tc := range tests {
		t.Run(tc.start, func(t *testing.T) {
			if gotTier := TierName(tc.start); gotTier != tc.wantTier {
				t.Fatalf("TierName(%q) = %q, want %q", tc.start, gotTier, tc.wantTier)
			}
			got := FallbackChain(tc.start)
			if !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("FallbackChain(%q) = %v, want %v", tc.start, got, tc.want)
			}
			// Ensure no clamping/cycling past the end of the tier.
			last := tc.want[len(tc.want)-1]
			if step := ModelAtFallbackStep(tc.start, len(tc.want)+5); step != last {
				t.Fatalf("expected clamping to %q, got %q", last, step)
			}
		})
	}
}

func TestFallbackChainsHaveNoCycles(t *testing.T) {
	for _, start := range PrimaryModels {
		chain := FallbackChain(start)
		if len(chain) == 0 {
			t.Fatalf("empty fallback chain for %q", start)
		}
		startTier := TierName(start)
		seen := make(map[string]bool, len(chain))
		for _, m := range chain {
			if seen[m] {
				t.Fatalf("cycle detected in fallback chain for %q: %v", start, chain)
			}
			seen[m] = true
			if TierName(m) != startTier {
				t.Fatalf("cross-tier leak in fallback chain for %q (tier=%q): found %q (tier=%q) in %v",
					start, startTier, m, TierName(m), chain)
			}
		}
		// ModelAtFallbackStep must clamp cleanly at the last model in the tier.
		last := chain[len(chain)-1]
		for step := 0; step <= len(chain)+5; step++ {
			got := ModelAtFallbackStep(start, step)
			want := last
			if step < len(chain) {
				want = chain[step]
			}
			if got != want {
				t.Fatalf("ModelAtFallbackStep(%q, %d) = %q, want %q", start, step, got, want)
			}
		}
	}
}

func TestMapReasoningForModel(t *testing.T) {
	// Flash/Pro family models receive thinkingLevel directly.
	flashModels := []string{ModelHelium, ModelHydrogen, ModelFlash38, ModelFlash36, ModelFlash3, "gemini-3-flash-preview"}
	for _, m := range flashModels {
		for _, eff := range SupportedEfforts {
			gotEff, cfg := MapReasoningForModel(m, eff)
			if gotEff != eff {
				t.Fatalf("model %s effort %s: got %q", m, eff, gotEff)
			}
			wantLevel := map[string]string{"low": "LOW", "medium": "MEDIUM", "high": "HIGH"}[eff]
			if cfg["thinkingLevel"] != wantLevel {
				t.Fatalf("model %s effort %s: thinkingLevel=%v, want %s", m, eff, cfg["thinkingLevel"], wantLevel)
			}
		}
	}

	// Lite models softly map effort to thinkingBudget (no thinkingLevel -> avoids 400).
	for _, m := range []string{ModelFlashLite35, ModelFlashLite31} {
		gotEff, cfg := MapReasoningForModel(m, "high")
		if gotEff != "medium" {
			t.Fatalf("%s: expected high -> medium soft mapping for lite model, got %q", m, gotEff)
		}
		if _, hasLevel := cfg["thinkingLevel"]; hasLevel {
			t.Fatalf("%s: expected no thinkingLevel for lite model, got %+v", m, cfg)
		}
		if cfg["thinkingBudget"] != 4096 {
			t.Fatalf("%s: expected thinkingBudget=4096, got %v", m, cfg["thinkingBudget"])
		}
		gotEffLow, cfgLow := MapReasoningForModel(m, "low")
		if gotEffLow != "low" || cfgLow["thinkingBudget"] != 1024 {
			t.Fatalf("%s: expected low -> (low, 1024), got (%q, %+v)", m, gotEffLow, cfgLow)
		}
	}

	// Gemma models never receive thinkingConfig (both canonical IDs and short aliases).
	for _, m := range []string{ModelGemma4_31B, ModelGemma4_26B, "gemma-4-31b", "gemma-4-26b", "gemma-3-27b"} {
		for _, eff := range SupportedEfforts {
			if gotEff, cfg := MapReasoningForModel(m, eff); gotEff != "" || cfg != nil {
				t.Fatalf("expected gemma model %s (effort %s) to omit thinkingConfig, got eff=%q cfg=%+v", m, eff, gotEff, cfg)
			}
		}
	}

	// Unknown model omits thinkingConfig safely.
	if eff, cfg := MapReasoningForModel("custom-unknown-model", "high"); eff != "" || cfg != nil {
		t.Fatalf("expected unknown model to omit thinkingConfig, got eff=%q cfg=%+v", eff, cfg)
	}
}

func TestGemmaAliasesAndCanonicalIDs(t *testing.T) {
	if ModelGemma4_31B != "gemma-4-31b-it" {
		t.Fatalf("ModelGemma4_31B = %q, want gemma-4-31b-it", ModelGemma4_31B)
	}
	if ModelGemma4_26B != "gemma-4-26b-a4b-it" {
		t.Fatalf("ModelGemma4_26B = %q, want gemma-4-26b-a4b-it", ModelGemma4_26B)
	}

	aliasCases := []struct {
		raw       string
		wantModel string
		wantEff   string
	}{
		{"gemma-4-31b", "gemma-4-31b-it", ""},
		{"models/gemma-4-31b", "gemma-4-31b-it", ""},
		{"gemma-4-31b-high", "gemma-4-31b-it", "high"},
		{"gemma-4-31b-it", "gemma-4-31b-it", ""},
		{"gemma-4-26b", "gemma-4-26b-a4b-it", ""},
		{"models/gemma-4-26b", "gemma-4-26b-a4b-it", ""},
		{"gemma-4-26b-low", "gemma-4-26b-a4b-it", "low"},
		{"gemma-4-26b-a4b-it", "gemma-4-26b-a4b-it", ""},
	}
	for _, tc := range aliasCases {
		gotModel, gotEff := ParseModelAndEffort(tc.raw)
		if gotModel != tc.wantModel || gotEff != tc.wantEff {
			t.Fatalf("ParseModelAndEffort(%q) = (%q, %q), want (%q, %q)", tc.raw, gotModel, gotEff, tc.wantModel, tc.wantEff)
		}
	}

	if got := CanonicalizeModel("gemma-4-31b"); got != "gemma-4-31b-it" {
		t.Fatalf("CanonicalizeModel(gemma-4-31b) = %q, want gemma-4-31b-it", got)
	}
	if got := CanonicalizeModel("gemma-4-26b"); got != "gemma-4-26b-a4b-it" {
		t.Fatalf("CanonicalizeModel(gemma-4-26b) = %q, want gemma-4-26b-a4b-it", got)
	}

	if got := replaceModelInPath("/v1beta/models/gemma-4-31b:generateContent", 0); got != "/v1beta/models/gemma-4-31b-it:generateContent" {
		t.Fatalf("replaceModelInPath step 0 = %q", got)
	}
	if got := replaceModelInPath("/v1beta/models/gemma-4-31b:generateContent", 1); got != "/v1beta/models/gemma-4-26b-a4b-it:generateContent" {
		t.Fatalf("replaceModelInPath step 1 = %q", got)
	}
	if got := replaceModelInPath("/v1beta/models/gemma-4-31b:generateContent", 2); got != "/v1beta/models/gemma-4-26b-a4b-it:generateContent" {
		t.Fatalf("replaceModelInPath step 2 should clamp inside gemma tier, got %q", got)
	}
	if got := replaceModelInPath("/v1beta/models/gemma-4-26b:generateContent", 1); got != "/v1beta/models/gemma-4-31b-it:generateContent" {
		t.Fatalf("replaceModelInPath reverse gemma step 1 = %q", got)
	}
	if got := CanonicalizeModel("gemini-3-flash"); got != "gemini-3-flash-preview" {
		t.Fatalf("CanonicalizeModel(gemini-3-flash) = %q, want gemini-3-flash-preview", got)
	}
}

func TestIsGemmaModel(t *testing.T) {
	tests := []struct {
		model string
		want  bool
	}{
		{ModelGemma4_31B, true},
		{ModelGemma4_26B, true},
		{"gemma-4-31b", true},
		{"gemma-4-26b", true},
		{"gemma-3-27b", true},
		{"models/gemma-4-31b", true},
		{"  models/GEMMA-4-26B  ", true},
		{"gemma-4-31b-high", true},
		{ModelHelium, false},
		{ModelFlash36, false},
		{ModelFlashLite35, false},
		{"", false},
	}
	for _, tc := range tests {
		if got := IsGemmaModel(tc.model); got != tc.want {
			t.Fatalf("IsGemmaModel(%q) = %v, want %v", tc.model, got, tc.want)
		}
	}
}

func TestStripThinkingConfig(t *testing.T) {
	// Empty body returns empty body.
	if got := StripThinkingConfig(nil); got != nil {
		t.Fatalf("expected nil for nil body, got %v", got)
	}

	// Removes thinkingConfig and deletes generationConfig when it becomes empty.
	onlyThinking := []byte(`{"contents":[{"parts":[{"text":"hi"}]}],"generationConfig":{"thinkingConfig":{"thinkingLevel":"HIGH"}}}`)
	out := StripThinkingConfig(onlyThinking)
	var m map[string]any
	if err := json.Unmarshal(out, &m); err != nil {
		t.Fatalf("unmarshal failed: %v", err)
	}
	if _, hasGen := m["generationConfig"]; hasGen {
		t.Fatalf("expected empty generationConfig to be removed, got %s", string(out))
	}

	// Preserves other generationConfig fields when removing thinkingConfig.
	withOtherFields := []byte(`{"contents":[{"parts":[{"text":"hi"}]}],"generationConfig":{"temperature":0.2,"responseMimeType":"application/json","thinkingConfig":{"thinkingBudget":2048}}}`)
	out2 := StripThinkingConfig(withOtherFields)
	var m2 map[string]any
	if err := json.Unmarshal(out2, &m2); err != nil {
		t.Fatalf("unmarshal failed: %v", err)
	}
	genCfg, ok := m2["generationConfig"].(map[string]any)
	if !ok {
		t.Fatalf("expected generationConfig to be preserved, got %s", string(out2))
	}
	if _, hasThinking := genCfg["thinkingConfig"]; hasThinking {
		t.Fatalf("expected thinkingConfig to be stripped, got %s", string(out2))
	}
	if genCfg["temperature"] != 0.2 {
		t.Fatalf("expected temperature=0.2 preserved, got %v", genCfg["temperature"])
	}
	if genCfg["responseMimeType"] != "application/json" {
		t.Fatalf("expected responseMimeType preserved, got %v", genCfg["responseMimeType"])
	}

	// No thinkingConfig present: returns original body unchanged.
	noThinking := []byte(`{"contents":[{"parts":[{"text":"hi"}]}],"generationConfig":{"temperature":0.5}}`)
	if got := StripThinkingConfig(noThinking); string(got) != string(noThinking) {
		t.Fatalf("expected unchanged body, got %s", string(got))
	}

	// Invalid JSON returns original body unchanged.
	badJSON := []byte(`{not valid json`)
	if got := StripThinkingConfig(badJSON); string(got) != string(badJSON) {
		t.Fatalf("expected invalid JSON unchanged, got %s", string(got))
	}
}

func TestApplyReasoningToGeminiBodyGemmaStripping(t *testing.T) {
	// Strips thinkingConfig for gemma-* even when effort == "" and override == false.
	bodyWithOther := []byte(`{"contents":[{"parts":[{"text":"hello"}]}],"generationConfig":{"temperature":0.3,"responseMimeType":"text/plain","thinkingConfig":{"thinkingLevel":"HIGH"}}}`)
	out := ApplyReasoningToGeminiBody(bodyWithOther, ModelGemma4_31B, "", false)
	var parsed map[string]any
	if err := json.Unmarshal(out, &parsed); err != nil {
		t.Fatalf("unmarshal failed: %v", err)
	}
	genCfg, ok := parsed["generationConfig"].(map[string]any)
	if !ok {
		t.Fatalf("expected generationConfig to remain, got %s", string(out))
	}
	if _, hasThinking := genCfg["thinkingConfig"]; hasThinking {
		t.Fatalf("expected thinkingConfig stripped for gemma with empty effort and override=false, got %s", string(out))
	}
	if genCfg["temperature"] != 0.3 || genCfg["responseMimeType"] != "text/plain" {
		t.Fatalf("expected other generationConfig fields preserved, got %+v", genCfg)
	}

	// Removes generationConfig completely when thinkingConfig was the only field.
	bodyOnlyThinking := []byte(`{"contents":[{"parts":[{"text":"hello"}]}],"generationConfig":{"thinkingConfig":{"thinkingBudget":1024}}}`)
	outOnly := ApplyReasoningToGeminiBody(bodyOnlyThinking, ModelGemma4_26B, "high", true)
	var parsedOnly map[string]any
	if err := json.Unmarshal(outOnly, &parsedOnly); err != nil {
		t.Fatalf("unmarshal failed: %v", err)
	}
	if _, hasGen := parsedOnly["generationConfig"]; hasGen {
		t.Fatalf("expected empty generationConfig removed for gemma, got %s", string(outOnly))
	}

	// Also strips for non-primary gemma-* models like gemma-3-27b with empty effort.
	outOtherGemma := ApplyReasoningToGeminiBody(bodyOnlyThinking, "models/gemma-3-27b", "", false)
	var parsedOther map[string]any
	if err := json.Unmarshal(outOtherGemma, &parsedOther); err != nil {
		t.Fatalf("unmarshal failed: %v", err)
	}
	if _, hasGen := parsedOther["generationConfig"]; hasGen {
		t.Fatalf("expected empty generationConfig removed for models/gemma-3-27b, got %s", string(outOtherGemma))
	}
}

func TestReasoningPreservedAcrossFallbackOn429(t *testing.T) {
	p := newTestPool(t, "k1\nk2\nk3\nk4\n")
	h := NewHandler(p)

	type seenReq struct {
		path          string
		thinkingLevel string
	}
	var seen []seenReq

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		var payload struct {
			GenerationConfig struct {
				ThinkingConfig struct {
					ThinkingLevel string `json:"thinkingLevel"`
				} `json:"thinkingConfig"`
			} `json:"generationConfig"`
		}
		_ = json.Unmarshal(body, &payload)
		seen = append(seen, seenReq{
			path:          r.URL.Path,
			thinkingLevel: payload.GenerationConfig.ThinkingConfig.ThinkingLevel,
		})
		if strings.Contains(r.URL.Path, ModelHelium) {
			w.WriteHeader(http.StatusTooManyRequests)
			_, _ = w.Write([]byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))
			return
		}
		w.WriteHeader(http.StatusOK)
	}))
	defer srv.Close()

	for _, s := range p.SnapshotSlots() {
		s.Client = srv.Client()
	}

	reqBody := `{"contents":[{"parts":[{"text":"hi"}]}]}`
	origURL := srv.URL + "/v1beta/models/gemini-helium:generateContent"

	resp, _, release, err := h.doWithRetry(context.Background(), ModelHelium, func(s *pool.Slot) (*http.Request, error) {
		req, err := http.NewRequestWithContext(context.Background(), http.MethodPost, origURL, io.NopCloser(
			jsonReader(reqBody),
		))
		if err != nil {
			return nil, err
		}
		req.Header.Set("Content-Type", "application/json")
		req.Header.Set("X-Reasoning-Effort", "high")
		return req, nil
	})
	if err != nil {
		t.Fatalf("expected fallback success, got %v", err)
	}
	resp.Body.Close()
	release()

	if len(seen) != 2 {
		t.Fatalf("expected 2 attempts (immediate horizontal fallback helium -> hydrogen), got %d: %+v", len(seen), seen)
	}
	if seen[0].path != "/v1beta/models/gemini-helium:generateContent" {
		t.Fatalf("unexpected initial attempt: %+v", seen[0])
	}
	if seen[1].path != "/v1beta/models/gemini-4-hydrogen:generateContent" {
		t.Fatalf("expected immediate horizontal fallback to gemini-4-hydrogen on attempt 2, got %+v", seen[1])
	}
	for i, sr := range seen {
		if sr.thinkingLevel != "HIGH" {
			t.Fatalf("attempt %d: expected thinkingLevel=HIGH, got %q", i+1, sr.thinkingLevel)
		}
	}
}

func TestLiteFallbackChainsOn429(t *testing.T) {
	cases := []struct {
		name      string
		start     string
		neighbor  string
		wantOrder []string
	}{
		{
			name:      "lite_35_to_31_isolated",
			start:     ModelFlashLite35,
			neighbor:  ModelFlashLite31,
			wantOrder: []string{ModelFlashLite35, ModelFlashLite31},
		},
		{
			name:      "lite_31_to_35_isolated",
			start:     ModelFlashLite31,
			neighbor:  ModelFlashLite35,
			wantOrder: []string{ModelFlashLite31, ModelFlashLite35},
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			p := newTestPool(t, "k1\nk2\nk3\nk4\nk5\nk6\n")
			h := NewHandler(p)
			h.TierRetryBackoff = 10 * time.Millisecond

			type seenReq struct {
				path           string
				thinkingLevel  string
				thinkingBudget float64
				hasLevel       bool
				hasBudget      bool
			}
			var seen []seenReq

			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				body, _ := io.ReadAll(r.Body)
				var payload map[string]any
				_ = json.Unmarshal(body, &payload)
				genCfg, _ := payload["generationConfig"].(map[string]any)
				thinkingCfg, _ := genCfg["thinkingConfig"].(map[string]any)

				level, hasLevel := thinkingCfg["thinkingLevel"].(string)
				budget, hasBudget := thinkingCfg["thinkingBudget"].(float64)

				seen = append(seen, seenReq{
					path:           r.URL.Path,
					thinkingLevel:  level,
					thinkingBudget: budget,
					hasLevel:       hasLevel,
					hasBudget:      hasBudget,
				})

				// Both lite models return 429; router must NEVER leave the lite tier for flash3.
				w.WriteHeader(http.StatusTooManyRequests)
				_, _ = w.Write([]byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))
			}))
			defer srv.Close()

			for _, s := range p.SnapshotSlots() {
				s.Client = srv.Client()
			}

			reqBody := `{"contents":[{"parts":[{"text":"hi"}]}]}`
			origURL := srv.URL + "/v1beta/models/" + tc.start + ":generateContent"

			resp, _, release, err := h.doWithRetry(context.Background(), tc.start, func(s *pool.Slot) (*http.Request, error) {
				req, err := http.NewRequestWithContext(context.Background(), http.MethodPost, origURL, io.NopCloser(
					jsonReader(reqBody),
				))
				if err != nil {
					return nil, err
				}
				req.Header.Set("Content-Type", "application/json")
				req.Header.Set("X-Reasoning-Effort", "high")
				return req, nil
			})
			if err != nil {
				t.Fatalf("expected original 429 HTTP response on tier exhaustion, got err=%v", err)
			}
			defer resp.Body.Close()
			defer release()

			if resp.StatusCode != http.StatusTooManyRequests {
				t.Fatalf("expected HTTP 429 passthrough when lite tier exhausted, got %d", resp.StatusCode)
			}

			var firstRoundOrder []string
			for i, sr := range seen {
				var model string
				switch {
				case strings.Contains(sr.path, ModelFlashLite35):
					model = ModelFlashLite35
					if !sr.hasBudget || sr.thinkingBudget != 4096 || sr.hasLevel {
						t.Fatalf("attempt %d (%s): expected thinkingBudget=4096 without thinkingLevel, got %+v", i+1, sr.path, sr)
					}
				case strings.Contains(sr.path, ModelFlashLite31):
					model = ModelFlashLite31
					if !sr.hasBudget || sr.thinkingBudget != 4096 || sr.hasLevel {
						t.Fatalf("attempt %d (%s): expected thinkingBudget=4096 without thinkingLevel, got %+v", i+1, sr.path, sr)
					}
				default:
					t.Fatalf("attempt %d: cross-tier leak detected! unexpected path %s", i+1, sr.path)
				}
				if i < 2 {
					firstRoundOrder = append(firstRoundOrder, model)
				}
			}
			if !reflect.DeepEqual(firstRoundOrder, tc.wantOrder) {
				t.Fatalf("first round order = %v, want %v (seen=%+v)", firstRoundOrder, tc.wantOrder, seen)
			}
		})
	}
}

func TestGemmaStripsThinkingConfigDirectAndFallback(t *testing.T) {
	cases := []struct {
		name   string
		header string
	}{
		{name: "with_reasoning_effort_header", header: "high"},
		{name: "without_reasoning_effort_header", header: ""},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			p := newTestPool(t, "k1\nk2\nk3\nk4\nk5\nk6\n")
			h := NewHandler(p)
			h.TierRetryBackoff = 10 * time.Millisecond

			type seenReq struct {
				path        string
				hasThinking bool
				hasTemp     bool
			}
			var seen []seenReq

			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				body, _ := io.ReadAll(r.Body)
				var payload map[string]any
				_ = json.Unmarshal(body, &payload)
				genCfg, _ := payload["generationConfig"].(map[string]any)
				_, hasThinking := genCfg["thinkingConfig"]
				_, hasTemp := genCfg["temperature"]

				seen = append(seen, seenReq{
					path:        r.URL.Path,
					hasThinking: hasThinking,
					hasTemp:     hasTemp,
				})

				// Both gemma models return 429; router must NEVER downgrade to flash-lite.
				w.WriteHeader(http.StatusTooManyRequests)
				_, _ = w.Write([]byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))
			}))
			defer srv.Close()

			for _, s := range p.SnapshotSlots() {
				s.Client = srv.Client()
			}

			reqBody := `{"contents":[{"parts":[{"text":"hi"}]}],"generationConfig":{"temperature":0.4,"thinkingConfig":{"thinkingLevel":"HIGH"}}}`
			origURL := srv.URL + "/v1beta/models/gemma-4-31b-it:generateContent"

			resp, _, release, err := h.doWithRetry(context.Background(), "gemma-4-31b", func(s *pool.Slot) (*http.Request, error) {
				req, err := http.NewRequestWithContext(context.Background(), http.MethodPost, origURL, io.NopCloser(
					jsonReader(reqBody),
				))
				if err != nil {
					return nil, err
				}
				req.Header.Set("Content-Type", "application/json")
				if tc.header != "" {
					req.Header.Set("X-Reasoning-Effort", tc.header)
				}
				return req, nil
			})
			if err != nil {
				t.Fatalf("expected original 429 HTTP response on gemma tier exhaustion, got %v", err)
			}
			defer resp.Body.Close()
			defer release()

			if resp.StatusCode != http.StatusTooManyRequests {
				t.Fatalf("expected HTTP 429 on gemma tier exhaustion, got %d", resp.StatusCode)
			}

			var saw31B, saw26B bool
			for i, sr := range seen {
				if strings.Contains(sr.path, ModelGemma4_31B) {
					saw31B = true
					if sr.hasThinking {
						t.Fatalf("attempt %d (%s): gemma-4-31b must NOT receive thinkingConfig", i+1, sr.path)
					}
					if !sr.hasTemp {
						t.Fatalf("attempt %d (%s): expected temperature preserved", i+1, sr.path)
					}
				} else if strings.Contains(sr.path, ModelGemma4_26B) {
					saw26B = true
					if sr.hasThinking {
						t.Fatalf("attempt %d (%s): gemma-4-26b must NOT receive thinkingConfig", i+1, sr.path)
					}
					if !sr.hasTemp {
						t.Fatalf("attempt %d (%s): expected temperature preserved", i+1, sr.path)
					}
				} else {
					t.Fatalf("attempt %d (%s): gemma tier leaked to foreign model!", i+1, sr.path)
				}
			}
			if !saw31B {
				t.Fatalf("expected request to gemma-4-31b, saw %+v", seen)
			}
			if !saw26B {
				t.Fatalf("expected horizontal fallback to gemma-4-26b, saw %+v", seen)
			}
		})
	}
}

func jsonReader(s string) io.Reader {
	return &strReader{s: s}
}

type strReader struct {
	s string
	i int
}

func (r *strReader) Read(p []byte) (int, error) {
	if r.i >= len(r.s) {
		return 0, io.EOF
	}
	n := copy(p, r.s[r.i:])
	r.i += n
	return n, nil
}
