package pool

import (
	"testing"
	"time"
)

func TestModelBreakerNilAndEmptySafety(t *testing.T) {
	var nilMB *ModelBreaker
	if !nilMB.Allow("gemini-3.6-flash") {
		t.Fatalf("nil ModelBreaker.Allow must return true")
	}
	if st := nilMB.State("gemini-3.6-flash"); st != BreakerClosed {
		t.Fatalf("nil ModelBreaker.State = %q, want %q", st, BreakerClosed)
	}
	nilMB.RecordSuccess("gemini-3.6-flash")
	nilMB.RecordModelFailure("gemini-3.6-flash", 0, true)
	nilMB.Reset()

	mb := NewModelBreaker()
	if !mb.Allow("") {
		t.Fatalf("empty model Allow must return true")
	}
	mb.RecordModelFailure("", 0, true)
	if st := mb.State(""); st != BreakerClosed {
		t.Fatalf("empty model State = %q, want %q", st, BreakerClosed)
	}
}

func TestModelBreakerThresholdsAndImmediate(t *testing.T) {
	now := time.Date(2026, 12, 21, 12, 0, 0, 0, time.UTC)
	mb := NewModelBreaker()
	mb.now = func() time.Time { return now }

	// Same key needs threshold*2 (18) failures to open.
	for i := 0; i < defaultModelBreakerThreshold*2-1; i++ {
		mb.RecordModelFailure("models/Gemini-3.6-Flash", 0, false)
		if mb.State("gemini-3.6-flash") != BreakerClosed {
			t.Fatalf("expected closed after %d failures on single key", i+1)
		}
	}
	mb.RecordModelFailure("gemini-3.6-flash", 0, false)
	if mb.State("gemini-3.6-flash") != BreakerCooling {
		t.Fatalf("expected cooling after %d failures on single key", defaultModelBreakerThreshold*2)
	}
	if mb.Allow("gemini-3.6-flash") {
		t.Fatalf("expected cooling breaker to deny requests")
	}
	if mb.IsHardOpen("gemini-3.6-flash") {
		t.Fatalf("expected 503-opened breaker to be soft-open (IsHardOpen=false)")
	}

	// Short 503 burst across distinct keys (< threshold=9) must NOT open breaker.
	for i := 0; i < defaultModelBreakerThreshold-1; i++ {
		mb.RecordModelFailure("gemini-helium", i, false)
		if mb.State("gemini-helium") != BreakerClosed {
			t.Fatalf("expected closed after %d distinct-key 503s (threshold=%d)", i+1, defaultModelBreakerThreshold)
		}
	}
	mb.RecordModelFailure("gemini-helium", defaultModelBreakerThreshold-1, false)
	if mb.State("gemini-helium") != BreakerCooling {
		t.Fatalf("expected cooling after %d distinct-key 503s", defaultModelBreakerThreshold)
	}
	if mb.IsHardOpen("gemini-helium") {
		t.Fatalf("expected 503-opened breaker NOT to be hard-open")
	}

	// Immediate failure (404) opens immediately as hard-open.
	mb.RecordModelFailure("gemini-missing", 0, true)
	if mb.State("gemini-missing") != BreakerCooling {
		t.Fatalf("expected immediate failure to open breaker")
	}
	if !mb.IsHardOpen("gemini-missing") {
		t.Fatalf("expected immediate 404 failure to set IsHardOpen=true")
	}
	if mb.Allow("gemini-missing") {
		t.Fatalf("expected immediately opened breaker to deny requests")
	}
}

func TestModelBreakerHalfOpenProbeAndEscalation(t *testing.T) {
	now := time.Date(2026, 12, 21, 12, 0, 0, 0, time.UTC)
	mb := NewModelBreaker()
	mb.now = func() time.Time { return now }

	// Cycle 1: 10s cooldown.
	mb.RecordModelFailure("gemini-pro", 0, true)
	if mb.Allow("gemini-pro") {
		t.Fatalf("expected denied during 10s cooldown")
	}

	now = now.Add(9 * time.Second)
	if mb.Allow("gemini-pro") {
		t.Fatalf("expected still denied at 9s before 10s cooldown elapses")
	}

	now = now.Add(1 * time.Second)
	if mb.State("gemini-pro") != BreakerHalfOpen {
		t.Fatalf("expected half_open after 10s cooldown")
	}
	allowed, release := mb.AllowProbe("gemini-pro")
	if !allowed {
		t.Fatalf("expected first half_open call to be admitted as probe")
	}
	if mb.Allow("gemini-pro") {
		t.Fatalf("expected second concurrent half_open call to be denied while probe is in flight")
	}

	// Canceled/inconclusive probe releases cleanly instead of deadlocking half_open forever.
	release()
	if !mb.CanAllow("gemini-pro") {
		t.Fatalf("expected CanAllow=true immediately after aborted half-open probe is released")
	}
	allowed2, release2 := mb.AllowProbe("gemini-pro")
	if !allowed2 {
		t.Fatalf("expected next probe to be admitted after aborted probe released")
	}

	// Probe fails -> gentle cap at 15s (no aggressive 1m/5m escalation).
	mb.RecordModelFailure("gemini-pro", 1, false)
	release2() // must be idempotent no-op after RecordModelFailure
	if mb.State("gemini-pro") != BreakerCooling {
		t.Fatalf("expected cooling after failed probe")
	}
	now = now.Add(14 * time.Second)
	if mb.Allow("gemini-pro") {
		t.Fatalf("expected denied before capped 15s cooldown elapses")
	}
	now = now.Add(1 * time.Second)
	allowed3, release3 := mb.AllowProbe("gemini-pro")
	if !allowed3 {
		t.Fatalf("expected probe allowed after 15s cooldown")
	}

	// Success closes breaker and resets escalation cycle.
	mb.RecordSuccess("gemini-pro")
	release3() // must be idempotent no-op after RecordSuccess
	if mb.State("gemini-pro") != BreakerClosed {
		t.Fatalf("expected closed after RecordSuccess")
	}
	if mb.IsHardOpen("gemini-pro") {
		t.Fatalf("expected IsHardOpen=false after RecordSuccess")
	}

	// Next trip starts back at 10s.
	mb.RecordModelFailure("gemini-pro", 0, true)
	now = now.Add(10 * time.Second)
	if !mb.Allow("gemini-pro") {
		t.Fatalf("expected probe allowed after reset 10s cooldown")
	}

	mb.Reset()
	if mb.State("gemini-pro") != BreakerClosed {
		t.Fatalf("expected closed after Reset")
	}
}

func TestModelBreakerCooldownCapAndFailureWindowDecay(t *testing.T) {
	now := time.Date(2026, 12, 21, 12, 0, 0, 0, time.UTC)
	mb := NewModelBreaker()
	mb.now = func() time.Time { return now }

	// Short, non-aggressive cooldown schedule: 10s -> 15s -> 15s ...
	want := []time.Duration{
		10 * time.Second,
		15 * time.Second,
		15 * time.Second,
		15 * time.Second,
	}
	for i, w := range want {
		if got := mb.cooldownFor(i + 1); got != w {
			t.Fatalf("cycle %d: cooldownFor = %v, want %v", i+1, got, w)
		}
	}

	// Sparse 503s separated by > failureWindow (2m) reset the failure streak instead of accumulating.
	for i := 0; i < 6; i++ {
		mb.RecordModelFailure("gemini-sparse", i, false)
	}
	now = now.Add(3 * time.Minute)
	for i := 6; i < 12; i++ {
		mb.RecordModelFailure("gemini-sparse", i, false)
	}
	if mb.State("gemini-sparse") != BreakerClosed {
		t.Fatalf("expected sparse 503s across >2m gap to decay and keep breaker closed, got %s", mb.State("gemini-sparse"))
	}

	// Soft-bypass 503 while already cooling must NOT push back the cooldown deadline.
	for i := 0; i < defaultModelBreakerThreshold; i++ {
		mb.RecordModelFailure("gemini-bypass", i, false)
	}
	if mb.State("gemini-bypass") != BreakerCooling {
		t.Fatalf("expected cooling")
	}
	now = now.Add(8 * time.Second)
	mb.RecordModelFailure("gemini-bypass", 99, false) // bypass probe failed 2s before expiry
	now = now.Add(2 * time.Second)                   // total 10s since initial open
	if !mb.CanAllow("gemini-bypass") {
		t.Fatalf("expected cooling deadline NOT to be pushed back by bypassed 503")
	}
}

func TestModelBreakerStatusHelpers(t *testing.T) {
	if !IsModelUnavailableStatus(404) || !IsModelUnavailableStatus(503) {
		t.Fatalf("expected 404 and 503 to be model unavailable statuses")
	}
	for _, code := range []int{200, 400, 401, 403, 429, 500} {
		if IsModelUnavailableStatus(code) {
			t.Fatalf("expected %d NOT to be model unavailable status", code)
		}
	}

	if !ShouldTripImmediate(404, nil) {
		t.Fatalf("expected 404 to trip immediate")
	}
	if !ShouldTripImmediate(400, []byte(`{"error":{"message":"Model not found"}}`)) {
		t.Fatalf("expected 400 model not found to trip immediate")
	}
	if !ShouldTripImmediate(400, []byte(`{"error":{"message":"This model does not exist"}}`)) {
		t.Fatalf("expected 400 model does not exist to trip immediate")
	}
	if !ShouldTripImmediate(400, []byte(`{"error":{"message":"model is not supported for generateContent"}}`)) {
		t.Fatalf("expected 400 model not supported to trip immediate")
	}
	if ShouldTripImmediate(400, []byte(`{"error":{"message":"API key not valid"}}`)) {
		t.Fatalf("expected 400 invalid API key NOT to trip immediate")
	}
	if ShouldTripImmediate(503, []byte(`{"error":{"message":"model not found"}}`)) {
		t.Fatalf("expected 503 NOT to trip immediate")
	}
}
