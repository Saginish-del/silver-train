package pool

import (
	"context"
	"errors"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

func newTestPool(t *testing.T, keys []string) *Pool {
	t.Helper()
	dir := t.TempDir()
	keysFile := filepath.Join(dir, "keys.txt")
	proxiesFile := filepath.Join(dir, "proxies.txt")
	if err := os.WriteFile(keysFile, []byte(strings.Join(keys, "\n")+"\n"), 0600); err != nil {
		t.Fatalf("write keys: %v", err)
	}
	if err := os.WriteFile(proxiesFile, []byte(""), 0600); err != nil {
		t.Fatalf("write proxies: %v", err)
	}
	p, err := NewPool(keysFile, proxiesFile)
	if err != nil {
		t.Fatalf("NewPool: %v", err)
	}
	return p
}

func TestMaskProxy(t *testing.T) {
	tests := []struct {
		name string
		raw  string
		want string
	}{
		{
			name: "empty",
			raw:  "",
			want: "",
		},
		{
			name: "http with password",
			raw:  "http://alice:s3cr3t@1.2.3.4:8080",
			want: "http://***:***@1.2.3.4:8080",
		},
		{
			name: "socks5 with password",
			raw:  "socks5://bob:hunter2@proxy.example.com:1080",
			want: "socks5://***:***@proxy.example.com:1080",
		},
		{
			name: "without password",
			raw:  "http://1.2.3.4:8080",
			want: "http://1.2.3.4:8080",
		},
	}

	for _, tc := range tests {
		t.Run(tc.name, func(t *testing.T) {
			got := MaskProxy(tc.raw)
			if got != tc.want {
				t.Fatalf("MaskProxy(%q) = %q, want %q", tc.raw, got, tc.want)
			}
		})
	}
}

func TestStatelessRoundRobinAndCooldownSkip(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002", "key-2-000000003"})

	// Stateless rotation cycles evenly 0 -> 1 -> 2 -> 0 -> 1 -> 2 without ever marking slots busy.
	for step := 0; step < 6; step++ {
		slot, err := p.AcquireSlotForModel(context.Background(), "gemini-3.5-flash-lite", nil)
		if err != nil || slot == nil {
			t.Fatalf("step %d: AcquireSlotForModel failed: %v", step, err)
		}
		wantIdx := step % 3
		if slot.Index != wantIdx {
			t.Fatalf("step %d: got slot #%d, want #%d", step, slot.Index, wantIdx)
		}
	}

	st := p.Stats()
	if st.FreeKeys != 3 || st.LiveKeys != 3 {
		t.Fatalf("expected all 3 keys free & alive, got %+v", st)
	}
	for _, s := range st.Slots {
		if s.Status != "alive" {
			t.Fatalf("expected slot #%d status=alive, got %q", s.Index, s.Status)
		}
	}

	// Put slot #1 into global ErrorCooldownUntil -> rotation must skip #1 and alternate #0 and #2.
	p.MarkShortCooldown(p.slots[1], http.StatusServiceUnavailable, "overloaded")
	seen := make([]int, 0, 4)
	for i := 0; i < 4; i++ {
		s, err := p.SelectSlotForModel("gemini-3.5-flash-lite", nil)
		if err != nil {
			t.Fatalf("SelectSlotForModel: %v", err)
		}
		if s.Index == 1 {
			t.Fatalf("expected cooling slot #1 to be skipped")
		}
		seen = append(seen, s.Index)
	}
	if seen[0] == seen[1] || seen[1] == seen[2] {
		t.Fatalf("expected round-robin alternation between healthy slots 0 and 2, got %v", seen)
	}
}

func TestParallelStatelessRequestsDistributeEvenlyWithoutBlocking(t *testing.T) {
	const numKeys = 6
	const requestsPerKey = 12
	const totalReqs = numKeys * requestsPerKey

	keys := []string{
		"key-0-000000001",
		"key-1-000000002",
		"key-2-000000003",
		"key-3-000000004",
		"key-4-000000005",
		"key-5-000000006",
	}
	p := newTestPool(t, keys)

	var counts [numKeys]atomic.Int32
	startBarrier := make(chan struct{})
	var wg sync.WaitGroup
	errs := make(chan error, totalReqs)

	for i := 0; i < totalReqs; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			<-startBarrier
			slot, err := p.AcquireSlotForModel(context.Background(), "gemini-3.5-flash-lite", nil)
			if err != nil {
				errs <- err
				return
			}
			counts[slot.Index].Add(1)
		}()
	}

	start := time.Now()
	close(startBarrier)
	wg.Wait()
	elapsed := time.Since(start)
	close(errs)

	for err := range errs {
		t.Fatalf("parallel AcquireSlotForModel failed: %v", err)
	}
	if elapsed > 500*time.Millisecond {
		t.Fatalf("expected non-blocking stateless selection, took %v", elapsed)
	}

	for idx := 0; idx < numKeys; idx++ {
		if got := counts[idx].Load(); got != requestsPerKey {
			t.Fatalf("expected slot #%d to receive %d requests via round-robin, got %d", idx, requestsPerKey, got)
		}
	}

	// Now cool down 2 keys for gemini-3.5-flash-lite only; parallel burst must distribute evenly across the remaining 4 keys.
	p.Handle429ForModel(p.slots[1], "gemini-3.5-flash-lite", nil, []byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))
	p.Handle429ForModel(p.slots[4], "gemini-3.5-flash-lite", nil, []byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))

	for idx := range counts {
		counts[idx].Store(0)
	}
	const burst2 = 40 // 4 healthy keys * 10 each
	startBarrier2 := make(chan struct{})
	for i := 0; i < burst2; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			<-startBarrier2
			slot, err := p.AcquireSlotForModel(context.Background(), "gemini-3.5-flash-lite", nil)
			if err != nil {
				t.Errorf("AcquireSlotForModel with 2 cooling keys: %v", err)
				return
			}
			counts[slot.Index].Add(1)
		}()
	}
	close(startBarrier2)
	wg.Wait()

	if counts[1].Load() != 0 || counts[4].Load() != 0 {
		t.Fatalf("expected cooling slots #1 and #4 to receive 0 requests, got #1=%d #4=%d", counts[1].Load(), counts[4].Load())
	}
	for _, healthyIdx := range []int{0, 2, 3, 5} {
		if got := counts[healthyIdx].Load(); got != 10 {
			t.Fatalf("expected healthy slot #%d to receive 10 requests, got %d", healthyIdx, got)
		}
	}
}

func TestHandle429RetryDelay(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002", "key-2-000000003", "key-3-000000004"})

	// 1. Valid retryDelay ("12.5s") with ±15% jitter.
	bodyWithDelay := []byte(`{"error":{"code":429,"message":"Resource exhausted","details":[{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"12.5s"}]}}`)
	before := time.Now()
	p.Handle429(p.slots[0], bodyWithDelay)
	gotDur := p.slots[0].ErrorCooldownUntil.Sub(before)
	if gotDur < 10*time.Second || gotDur > 15*time.Second {
		t.Fatalf("expected ~12.5s cooldown (±15%%) from retryDelay, got %v", gotDur)
	}
	if !strings.Contains(p.slots[0].LastError, "12.5s") {
		t.Fatalf("expected LastError to mention 12.5s, got %q", p.slots[0].LastError)
	}

	// 2. Below minimum clamps to 5s.
	bodyTooShort := []byte(`{"error":{"details":[{"retryDelay":"1s"}]}}`)
	before = time.Now()
	p.Handle429(p.slots[1], bodyTooShort)
	gotDur = p.slots[1].ErrorCooldownUntil.Sub(before)
	if gotDur < 4*time.Second || gotDur > 7*time.Second {
		t.Fatalf("expected clamped ~5s cooldown, got %v", gotDur)
	}

	// 3. Above maximum clamps to 5m with ±15% jitter (capped at 5m).
	bodyTooLong := []byte(`{"error":{"details":[{"retryDelay":"900s"}]}}`)
	before = time.Now()
	p.Handle429(p.slots[2], bodyTooLong)
	gotDur = p.slots[2].ErrorCooldownUntil.Sub(before)
	if gotDur < 4*time.Minute+14*time.Second || gotDur > 5*time.Minute+time.Second {
		t.Fatalf("expected clamped 5m cooldown with ±15%% jitter, got %v", gotDur)
	}

	// 4. Without retryDelay falls back to exponential backoff starting at 15s (±15% jitter).
	bodyNoDelay := []byte(`{"error":{"code":429,"message":"Rate limit exceeded"}}`)
	before = time.Now()
	p.Handle429(p.slots[3], bodyNoDelay)
	gotDur = p.slots[3].ErrorCooldownUntil.Sub(before)
	if gotDur < 12*time.Second || gotDur > 18*time.Second {
		t.Fatalf("expected fallback ~15s backoff cooldown (±15%%), got %v", gotDur)
	}
	if p.slots[3].DailyBlocked {
		t.Fatalf("expected non-daily 429 not to set DailyBlocked")
	}
}

func TestClassify429AndResetBans(t *testing.T) {
	now := time.Date(2026, 12, 20, 10, 0, 0, 0, time.UTC)

	// 1. Retry-After seconds header overrides daily keyword.
	h := http.Header{}
	h.Set("Retry-After", "22")
	res := Classify429(h, []byte(`{"error":{"message":"Quota exceeded: GenerateRequestsPerDay"}}`), 0, now)
	if res.Kind != RateLimitRPM {
		t.Fatalf("expected short Retry-After to prevent daily ban, got %v", res.Kind)
	}
	if res.Cooldown != 22*time.Second {
		t.Fatalf("expected 22s cooldown, got %v", res.Cooldown)
	}

	// 2. Retry-After HTTP-date header.
	hDate := http.Header{}
	hDate.Set("Retry-After", now.Add(45*time.Second).UTC().Format(http.TimeFormat))
	resDate := Classify429(hDate, []byte(`{"error":{"message":"RESOURCE_EXHAUSTED"}}`), 0, now)
	if resDate.Kind != RateLimitRPM || resDate.Cooldown != 45*time.Second {
		t.Fatalf("expected HTTP-date 45s cooldown, got kind=%v dur=%v", resDate.Kind, resDate.Cooldown)
	}

	// 3. Explicit daily quota without short Retry-After triggers daily ban until 08:05 UTC.
	for _, body := range []string{
		`GenerateRequestsPerDay`,
		`quota metric PerDay exceeded`,
		`daily request limit reached`,
		`limit per day exceeded`,
		`FREE_TIER_REQUESTS_PER_DAY`,
	} {
		r := Classify429(nil, []byte(body), 0, now)
		if r.Kind != RateLimitDaily {
			t.Fatalf("expected daily ban for %q, got %v", body, r.Kind)
		}
		if r.DailyResetAt.Hour() != 8 || r.DailyResetAt.Minute() != 5 {
			t.Fatalf("expected 08:05 UTC reset, got %v", r.DailyResetAt)
		}
	}

	// 4. Plain RESOURCE_EXHAUSTED / RPM / TPM does NOT trigger daily ban; backoff steps 15s->30s->60s->120s->5m.
	want := []time.Duration{15 * time.Second, 30 * time.Second, 60 * time.Second, 120 * time.Second, 5 * time.Minute, 5 * time.Minute}
	for i, w := range want {
		r := Classify429(nil, []byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`), i, now)
		if r.Kind != RateLimitRPM || r.Cooldown != w {
			t.Fatalf("step %d: got kind=%v dur=%v, want rpm/%v", i, r.Kind, r.Cooldown, w)
		}
	}

	// 5. Stats exposes ban_kind/ban_until/ban_reason and ResetBans clears everything.
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002", "key-2-000000003"})
	p.Handle429Ex(p.slots[0], nil, []byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))
	p.Handle429Ex(p.slots[1], nil, []byte(`{"error":{"message":"GenerateRequestsPerDay"}}`))
	p.MarkDead(p.slots[2], "HTTP 403: invalid key")

	st := p.Stats()
	if st.Slots[0].BanKind != "cooldown" || st.Slots[0].BanUntil == "" || st.Slots[0].BanReason == "" {
		t.Fatalf("expected cooldown ban fields on slot 0, got %+v", st.Slots[0])
	}
	if st.Slots[1].BanKind != "daily" || st.Slots[1].BanUntil == "" || st.Slots[1].BanReason == "" {
		t.Fatalf("expected daily ban fields on slot 1, got %+v", st.Slots[1])
	}
	if st.Slots[2].BanKind != "dead" || st.Slots[2].BanReason == "" {
		t.Fatalf("expected dead ban fields on slot 2, got %+v", st.Slots[2])
	}

	reset := p.ResetBans()
	if reset != 3 {
		t.Fatalf("expected ResetBans to reset 3 slots, got %d", reset)
	}
	st = p.Stats()
	if st.FreeKeys != 3 || st.CooldownKeys != 0 || st.DailyBlocked != 0 || st.DeadKeys != 0 {
		t.Fatalf("expected all 3 slots free after ResetBans, got %+v", st)
	}
}

func TestDirectSlotsHaveDistinctClientsAndTransports(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002"})
	slots := p.SnapshotSlots()
	if len(slots) != 2 {
		t.Fatalf("expected 2 slots, got %d", len(slots))
	}
	if slots[0].Client == slots[1].Client {
		t.Fatalf("expected distinct *http.Client instances for direct slots")
	}
	if slots[0].Client.Transport == slots[1].Client.Transport {
		t.Fatalf("expected distinct *http.Transport instances for direct slots")
	}
	if slots[0].OrchestratorClient == slots[1].OrchestratorClient {
		t.Fatalf("expected distinct OrchestratorClient instances for direct slots")
	}
	if slots[0].OrchestratorClient.Transport == slots[1].OrchestratorClient.Transport {
		t.Fatalf("expected distinct OrchestratorClient.Transport instances for direct slots")
	}
}

func TestMarkSuccessClearsLastError(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002"})
	slots := p.SnapshotSlots()

	// Alive slot: LastError is cleared, other fields untouched.
	p.mu.Lock()
	slots[0].LastError = "temporary timeout"
	slots[0].DailyBlocked = true
	p.mu.Unlock()

	p.MarkSuccess(slots[0])

	p.mu.Lock()
	gotErr := slots[0].LastError
	gotDaily := slots[0].DailyBlocked
	p.mu.Unlock()
	if gotErr != "" {
		t.Fatalf("expected LastError to be cleared, got %q", gotErr)
	}
	if !gotDaily {
		t.Fatalf("expected MarkSuccess not to modify DailyBlocked")
	}

	// Dead slot: MarkSuccess must leave LastError untouched.
	p.MarkDead(slots[1], "HTTP 403: invalid key")
	p.MarkSuccess(slots[1])

	p.mu.Lock()
	deadErr := slots[1].LastError
	p.mu.Unlock()
	if deadErr != "HTTP 403: invalid key" {
		t.Fatalf("expected dead slot LastError to remain untouched, got %q", deadErr)
	}
}

func TestPerKeyPerModel429CooldownIsolation(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001"})
	slot := p.SnapshotSlots()[0]

	// 429 on gemini-helium must cool down only gemini-helium on this key.
	info := p.Handle429ForModel(slot, "gemini-helium", nil, []byte(`{"error":{"status":"RESOURCE_EXHAUSTED"}}`))
	if info.Daily || info.Until.IsZero() {
		t.Fatalf("expected non-daily cooldown on gemini-helium, got %+v", info)
	}

	// Acquiring for gemini-helium must not return slot #0 immediately.
	ctxShort, cancel := context.WithTimeout(context.Background(), 80*time.Millisecond)
	defer cancel()
	if s, err := p.AcquireSlotForModel(ctxShort, "gemini-helium", nil); s != nil || err == nil {
		t.Fatalf("expected slot #0 unavailable for gemini-helium, got slot=%v err=%v", s, err)
	}

	// Acquiring for gemini-3.6-flash must still succeed immediately on slot #0!
	s, err := p.AcquireSlotForModel(context.Background(), "gemini-3.6-flash", nil)
	if err != nil || s == nil || s.Index != 0 {
		t.Fatalf("expected slot #0 available for gemini-3.6-flash, got slot=%v err=%v", s, err)
	}

	// Daily quota ban on gemini-helium also keeps gemini-3.6-flash usable.
	p.Handle429ForModel(slot, "gemini-helium", nil, []byte(`{"error":{"message":"GenerateRequestsPerDay"}}`))
	if s, err := p.SelectSlotForModel("gemini-3.6-flash", nil); err != nil || s == nil {
		t.Fatalf("expected slot #0 usable for gemini-3.6-flash despite daily ban on gemini-helium, got slot=%v err=%v", s, err)
	}

	// MarkSuccessForModel clears consecutive count only for the matching model.
	p.MarkSuccessForModel(slot, "gemini-3.6-flash")
	p.mu.Lock()
	heliumMC := slot.ModelCooldowns["gemini-helium"]
	p.mu.Unlock()
	if heliumMC == nil || !heliumMC.DailyBlocked {
		t.Fatalf("expected gemini-helium daily state intact after success on gemini-3.6-flash")
	}
}

func TestPerProxyCooldownAffectsSharedProxyOnly(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002", "key-2-000000003"})
	p.mu.Lock()
	p.slots[0].Proxy = "http://dead-proxy:8080"
	p.slots[1].Proxy = "http://dead-proxy:8080"
	p.slots[2].Proxy = "http://healthy-proxy:8080"
	p.mu.Unlock()

	p.MarkProxyError(p.slots[0], context.DeadlineExceeded)
	if !p.IsProxyCooling("http://dead-proxy:8080") {
		t.Fatalf("expected dead-proxy to be in cooldown")
	}
	if p.IsProxyCooling("http://healthy-proxy:8080") {
		t.Fatalf("expected healthy-proxy NOT to be in cooldown")
	}

	// Slot #1 shares dead-proxy, so acquire must skip directly to slot #2.
	s, err := p.AcquireSlotForModel(context.Background(), "gemini-3.6-flash", nil)
	if err != nil || s == nil {
		t.Fatalf("expected healthy slot #2, got slot=%v err=%v", s, err)
	}
	if s.Index != 2 {
		t.Fatalf("expected slot #2 (healthy proxy), got slot #%d (proxy=%s)", s.Index, s.Proxy)
	}

	// MarkHeaderTimeout must NOT park the healthy proxy.
	p.MarkHeaderTimeout(p.slots[2], context.DeadlineExceeded)
	if p.IsProxyCooling("http://healthy-proxy:8080") {
		t.Fatalf("expected MarkHeaderTimeout NOT to park healthy-proxy")
	}
}

func TestReloadAndSaveAndReloadPreserveStateByKey(t *testing.T) {
	p := newTestPool(t, []string{"key-A-000000001", "key-B-000000002", "key-C-000000003"})

	errCD := time.Now().Add(2 * time.Minute)
	dailyUntil := time.Now().Add(6 * time.Hour)
	modelUntil := time.Now().Add(90 * time.Second)

	p.mu.Lock()
	// key-A (index 0): ErrorCooldownUntil + Consecutive429 + ModelCooldowns + BanKind/LastError
	p.slots[0].ErrorCooldownUntil = errCD
	p.slots[0].CooldownUntil = errCD
	p.slots[0].Consecutive429 = 3
	p.slots[0].BanKind = "cooldown"
	p.slots[0].BanReason = "RPM limit"
	p.slots[0].LastError = "429 RPM"
	p.slots[0].ModelCooldowns = map[string]*ModelCooldown{
		"gemini-helium": {Until: modelUntil, Consecutive429: 2, Reason: "rpm"},
	}

	// key-B (index 1): DailyBlocked
	p.slots[1].DailyBlocked = true
	p.slots[1].ErrorCooldownUntil = dailyUntil
	p.slots[1].CooldownUntil = dailyUntil
	p.slots[1].BanKind = "daily"
	p.slots[1].LastError = "daily quota"

	// key-C (index 2): Dead
	p.slots[2].Dead = true
	p.slots[2].BanKind = "dead"
	p.slots[2].LastError = "HTTP 403"
	p.mu.Unlock()

	// SaveAndReload: reorder keys, drop key-B, add key-D.
	// New order: 0=key-D, 1=key-C, 2=key-A
	if err := p.SaveAndReload("key-D-000000004\nkey-C-000000003\nkey-A-000000001\n", ""); err != nil {
		t.Fatalf("SaveAndReload: %v", err)
	}

	p.mu.Lock()
	if len(p.slots) != 3 {
		p.mu.Unlock()
		t.Fatalf("expected 3 slots, got %d", len(p.slots))
	}

	// key-D at index 0 must be completely clean.
	sD := p.slots[0]
	if sD.Key != "key-D-000000004" || sD.Dead || sD.DailyBlocked || sD.Consecutive429 != 0 || !sD.ErrorCooldownUntil.IsZero() {
		p.mu.Unlock()
		t.Fatalf("expected clean slot for new key-D at idx 0, got %+v", sD)
	}

	// key-C moved from index 2 -> 1, must stay Dead.
	sC := p.slots[1]
	if sC.Key != "key-C-000000003" || !sC.Dead || sC.BanKind != "dead" || sC.LastError != "HTTP 403" {
		p.mu.Unlock()
		t.Fatalf("expected key-C dead state preserved at idx 1, got %+v", sC)
	}

	// key-A moved from index 0 -> 2, must keep ErrorCooldownUntil, Consecutive429, ModelCooldowns.
	sA := p.slots[2]
	if sA.Key != "key-A-000000001" {
		p.mu.Unlock()
		t.Fatalf("expected key-A at idx 2, got %q", sA.Key)
	}
	if !sA.ErrorCooldownUntil.Equal(errCD) || sA.Consecutive429 != 3 || sA.LastError != "429 RPM" {
		p.mu.Unlock()
		t.Fatalf("expected key-A cooldown state preserved, got errCD=%v consec=%d err=%q", sA.ErrorCooldownUntil, sA.Consecutive429, sA.LastError)
	}
	if mc := sA.ModelCooldowns["gemini-helium"]; mc == nil || mc.Consecutive429 != 2 || !mc.Until.Equal(modelUntil) {
		p.mu.Unlock()
		t.Fatalf("expected key-A ModelCooldowns preserved, got %+v", sA.ModelCooldowns)
	}

	// Write DailyBlocked onto key-D, then Reload from disk.
	p.slots[0].DailyBlocked = true
	p.slots[0].ErrorCooldownUntil = dailyUntil
	p.slots[0].CooldownUntil = dailyUntil
	p.slots[0].Consecutive429 = 5
	p.slots[0].Dead = false
	p.mu.Unlock()

	if err := p.Reload(); err != nil {
		t.Fatalf("Reload: %v", err)
	}

	p.mu.Lock()
	defer p.mu.Unlock()
	if !p.slots[0].DailyBlocked || !p.slots[0].ErrorCooldownUntil.Equal(dailyUntil) || p.slots[0].Consecutive429 != 5 {
		t.Fatalf("expected Reload to preserve DailyBlocked/ErrorCooldownUntil/Consecutive429 for key-D, got %+v", p.slots[0])
	}
	if !p.slots[1].Dead {
		t.Fatalf("expected Reload to preserve Dead for key-C")
	}
}

func TestPerModel503AndTimeoutCooldownIsolationAndBoundedWait(t *testing.T) {
	p := newTestPool(t, []string{"key-single-000001"})
	slot := p.SnapshotSlots()[0]

	// 503 on gemini-helium cools ONLY gemini-helium; gemini-4-hydrogen stays immediately available.
	p.MarkShortCooldownForModel(slot, "gemini-helium", http.StatusServiceUnavailable, "overloaded")

	if p.HasEligibleSlotForModel("gemini-helium", nil, 100*time.Millisecond) {
		t.Fatalf("expected gemini-helium to be cooling (7s > 100ms)")
	}
	if !p.HasEligibleSlotForModel("gemini-4-hydrogen", nil, 0) {
		t.Fatalf("expected gemini-4-hydrogen to stay immediately eligible on same key")
	}

	got, err := p.AcquireSlotForModelWithWait(context.Background(), "gemini-4-hydrogen", nil, 0)
	if err != nil || got.Index != 0 {
		t.Fatalf("expected immediate slot #0 for gemini-4-hydrogen, got slot=%v err=%v", got, err)
	}

	// AcquireSlotForModelWithWait must fail fast when cooldown exceeds maxWait.
	start := time.Now()
	if _, err := p.AcquireSlotForModelWithWait(context.Background(), "gemini-helium", nil, 100*time.Millisecond); !errors.Is(err, ErrAllKeysExhausted) {
		t.Fatalf("expected ErrAllKeysExhausted for cooling gemini-helium, got %v", err)
	}
	if elapsed := time.Since(start); elapsed > 80*time.Millisecond {
		t.Fatalf("expected immediate return when earliestWake > maxWait, took %v", elapsed)
	}

	// Header timeout on gemini-4-hydrogen cools ONLY gemini-4-hydrogen; Stats counts the cooling slot.
	p.MarkHeaderTimeoutForModel(slot, "gemini-4-hydrogen", errors.New("timeout"))
	if p.HasEligibleSlotForModel("gemini-4-hydrogen", nil, 100*time.Millisecond) {
		t.Fatalf("expected gemini-4-hydrogen to be cooling after header timeout")
	}
	if st := p.Stats(); st.CooldownKeys != 1 {
		t.Fatalf("expected Stats().CooldownKeys=1, got %+v", st)
	}

	// Transient 60ms cooldown wakes cleanly within 200ms maxWait.
	p.ResetBans()
	p.MarkTransientCooldown(slot, 60*time.Millisecond)
	if !p.HasEligibleSlotForModel("gemini-helium", nil, 200*time.Millisecond) {
		t.Fatalf("expected transient 60ms cooldown to be eligible within 200ms maxWait")
	}
	woke, err := p.AcquireSlotForModelWithWait(context.Background(), "gemini-helium", nil, 250*time.Millisecond)
	if err != nil || woke.Index != 0 {
		t.Fatalf("expected slot #0 to wake from 60ms transient cooldown, got slot=%v err=%v", woke, err)
	}

	// ModelBreaker.CanAllow must not mutate BreakerCooling -> BreakerHalfOpen.
	mb := p.ModelBreaker()
	now := time.Now()
	mb.now = func() time.Time { return now }
	mb.RecordModelFailure("gemini-helium", 0, true)
	if mb.CanAllow("gemini-helium") {
		t.Fatalf("expected CanAllow=false while cooling")
	}
	mb.now = func() time.Time { return now.Add(time.Minute) }
	if !mb.CanAllow("gemini-helium") {
		t.Fatalf("expected CanAllow=true once cooldown elapsed")
	}
	// Still not transitioned to HalfOpen until Allow() is called.
	if !mb.CanAllow("gemini-helium") {
		t.Fatalf("expected repeated CanAllow=true without mutating breaker state")
	}
	if !mb.Allow("gemini-helium") {
		t.Fatalf("expected first Allow=true for half-open probe")
	}
	if mb.CanAllow("gemini-helium") {
		t.Fatalf("expected CanAllow=false while half-open probe is in flight")
	}
}

func TestResetBansSkipsExpiredCooldownsAndNetworkErrorDoesNotShortenLongerCooldown(t *testing.T) {
	p := newTestPool(t, []string{"key-0-000000001", "key-1-000000002"})
	slots := p.SnapshotSlots()

	// Expired cooldown metadata on slot 0 must not inflate ResetBans count.
	past := time.Now().Add(-time.Minute)
	p.mu.Lock()
	slots[0].CooldownUntil = past
	slots[0].ErrorCooldownUntil = past
	slots[0].BanKind = "cooldown"
	slots[0].BanReason = "stale expired reason"
	slots[0].ModelCooldowns = map[string]*ModelCooldown{
		"gemini-3.6-flash": {Until: past, Reason: "HTTP 503"},
	}
	p.mu.Unlock()

	// Active long cooldown on slot 1 must not be shortened by MarkNetworkError.
	longUntil := time.Now().Add(2 * time.Minute)
	p.mu.Lock()
	slots[1].CooldownUntil = longUntil
	slots[1].ErrorCooldownUntil = longUntil
	slots[1].BanKind = "cooldown"
	p.mu.Unlock()

	p.MarkNetworkError(slots[1], errors.New("connection reset"))
	p.mu.Lock()
	gotUntil := slots[1].ErrorCooldownUntil
	p.mu.Unlock()
	if gotUntil.Before(longUntil) {
		t.Fatalf("MarkNetworkError shortened existing cooldown from %v to %v", longUntil, gotUntil)
	}

	if cleared := p.ResetBans(); cleared != 1 {
		t.Fatalf("expected ResetBans to count only actively cooling slot #1 (got %d)", cleared)
	}
}
