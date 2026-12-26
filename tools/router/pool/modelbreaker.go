package pool

import (
	"strings"
	"sync"
	"time"
)

// ModelBreakerState represents the admission state of a single model across the whole router.
type ModelBreakerState string

const (
	BreakerClosed   ModelBreakerState = "closed"
	BreakerCooling  ModelBreakerState = "cooling"
	BreakerHalfOpen ModelBreakerState = "half_open"
)

const (
	defaultModelBreakerThreshold     = 9
	defaultModelBreakerCooldown      = 10 * time.Second
	defaultModelBreakerMaxCooldown   = 15 * time.Second
	defaultModelBreakerFailureWindow = 2 * time.Minute
	defaultModelBreakerProbeTimeout  = 4 * time.Minute
	maxModelBreakerEntries           = 1024
	modelBreakerIdleEvict            = 30 * time.Minute
)

type modelBreakerEntry struct {
	state        ModelBreakerState
	hardOpen     bool // true when opened via immediate failure (e.g. 404 model not found)
	failures     int
	cooldowns    int
	until        time.Time
	lastFailure  time.Time
	lastKeySet   map[int]bool // distinct slot indices that contributed to the current failure streak
	probeID      uint64
	probeStarted time.Time
}

// ModelBreaker tracks per-model health shared across all parallel agents.
//
// Rules:
//   - Only model-scoped or systemic failures (404, 503, or sustained series across distinct keys)
//     should be recorded here. Individual key 429s, single timeouts, and client cancels MUST NOT
//     open a model breaker.
//   - After a short cooldown (10-15s) elapses, the breaker transitions to half-open and admits a
//     single probe request. Callers should use AllowProbe and invoke its release callback when the
//     attempt finishes so canceled or inconclusive probes never strand the breaker in half-open.
type ModelBreaker struct {
	mu            sync.Mutex
	threshold     int
	baseCD        time.Duration
	maxCD         time.Duration
	failureWindow time.Duration
	probeTimeout  time.Duration
	entries       map[string]*modelBreakerEntry
	now           func() time.Time
}

// NewModelBreaker creates a bounded in-memory per-model circuit breaker.
func NewModelBreaker() *ModelBreaker {
	return &ModelBreaker{
		threshold:     defaultModelBreakerThreshold,
		baseCD:        defaultModelBreakerCooldown,
		maxCD:         defaultModelBreakerMaxCooldown,
		failureWindow: defaultModelBreakerFailureWindow,
		probeTimeout:  defaultModelBreakerProbeTimeout,
		entries:       make(map[string]*modelBreakerEntry),
		now:           time.Now,
	}
}

func noopProbeRelease() {}

// Allow reports whether a request for model may proceed right now.
// When a cooling window has elapsed, it transitions the model to half-open to allow a probe.
// Prefer AllowProbe so callers release the half-open slot if the probe is canceled or inconclusive.
func (mb *ModelBreaker) Allow(model string) bool {
	allowed, _ := mb.AllowProbe(model)
	return allowed
}

// AllowProbe reports whether a request for model may proceed right now and returns a release
// callback that MUST be called when the attempt completes. If the probe exited without recording
// a success or model failure (e.g. client cancel, 429, or slot acquire failure), release returns
// the breaker to ready-to-probe state instead of permanently stranding it in half-open.
func (mb *ModelBreaker) AllowProbe(model string) (bool, func()) {
	if mb == nil {
		return true, noopProbeRelease
	}
	key := normalizeModelKey(model)
	if key == "" {
		return true, noopProbeRelease
	}

	mb.mu.Lock()
	defer mb.mu.Unlock()

	e, ok := mb.entries[key]
	if !ok {
		return true, noopProbeRelease
	}
	now := mb.now()
	switch e.state {
	case BreakerClosed:
		return true, noopProbeRelease
	case BreakerCooling:
		if now.Before(e.until) {
			return false, noopProbeRelease
		}
		e.state = BreakerHalfOpen
		e.failures = 0
		e.lastKeySet = nil
		e.probeID++
		e.probeStarted = now
		token := e.probeID
		return true, func() { mb.releaseProbe(key, token) }
	case BreakerHalfOpen:
		// Safety valve: if a caller used Allow() without releasing a probe and it stalled
		// beyond probeTimeout, allow a fresh probe to break the deadlock.
		if mb.probeTimeout > 0 && !e.probeStarted.IsZero() && now.Sub(e.probeStarted) >= mb.probeTimeout {
			e.probeID++
			e.probeStarted = now
			token := e.probeID
			return true, func() { mb.releaseProbe(key, token) }
		}
		// Admit a single probe while half-open; other concurrent requests skip to fallback.
		return false, noopProbeRelease
	default:
		return true, noopProbeRelease
	}
}

func (mb *ModelBreaker) releaseProbe(key string, token uint64) {
	if mb == nil || key == "" || token == 0 {
		return
	}
	mb.mu.Lock()
	defer mb.mu.Unlock()

	e, ok := mb.entries[key]
	if !ok || e.state != BreakerHalfOpen || e.probeID != token {
		return
	}
	// Return to cooling with the already-elapsed e.until so the next request immediately
	// becomes the half-open probe without escalating cooldown cycles.
	e.state = BreakerCooling
	e.probeStarted = time.Time{}
}

// RecordSuccess resets the model breaker to closed.
func (mb *ModelBreaker) RecordSuccess(model string) {
	if mb == nil {
		return
	}
	key := normalizeModelKey(model)
	if key == "" {
		return
	}

	mb.mu.Lock()
	defer mb.mu.Unlock()

	e, ok := mb.entries[key]
	if !ok {
		return
	}
	if e.state == BreakerClosed && !e.hardOpen && e.failures == 0 && e.cooldowns == 0 {
		return
	}
	e.state = BreakerClosed
	e.hardOpen = false
	e.failures = 0
	e.cooldowns = 0
	e.until = time.Time{}
	e.lastKeySet = nil
	e.probeID++
	e.probeStarted = time.Time{}
}

// RecordModelFailure records a model-scoped failure (e.g. 404 or 503).
// When immediate is true (e.g. 404 model not found), the breaker opens right away as hard-open.
// Otherwise it requires either threshold distinct keys OR threshold*2 total failures within
// failureWindow before opening for a short 10-15s cooldown.
func (mb *ModelBreaker) RecordModelFailure(model string, slotIndex int, immediate bool) {
	if mb == nil {
		return
	}
	key := normalizeModelKey(model)
	if key == "" {
		return
	}

	mb.mu.Lock()
	defer mb.mu.Unlock()

	now := mb.now()
	e, ok := mb.entries[key]
	if !ok {
		mb.evictLocked(now)
		e = &modelBreakerEntry{state: BreakerClosed}
		mb.entries[key] = e
	}

	// If the model is already actively cooling from transient 503s and a soft-bypass probe
	// also gets a 503, do not escalate or push back its cooldown timer so the scheduled
	// half-open probe fires on time.
	if e.state == BreakerCooling && now.Before(e.until) {
		e.lastFailure = now
		if immediate {
			e.hardOpen = true
			e.until = now.Add(mb.cooldownFor(e.cooldowns))
		}
		return
	}

	// Decay stale failure streaks when isolated 503s are far apart in time.
	if e.state == BreakerClosed && mb.failureWindow > 0 && !e.lastFailure.IsZero() && now.Sub(e.lastFailure) > mb.failureWindow {
		e.failures = 0
		e.lastKeySet = nil
	}

	e.lastFailure = now
	e.failures++
	if slotIndex >= 0 {
		if e.lastKeySet == nil {
			e.lastKeySet = make(map[int]bool)
		}
		e.lastKeySet[slotIndex] = true
	}

	shouldOpen := immediate ||
		e.state == BreakerHalfOpen ||
		len(e.lastKeySet) >= mb.threshold ||
		e.failures >= mb.threshold*2

	if !shouldOpen {
		return
	}

	wasHalfOpen := e.state == BreakerHalfOpen
	e.cooldowns++
	dur := mb.cooldownFor(e.cooldowns)
	e.state = BreakerCooling
	e.hardOpen = immediate || (e.hardOpen && wasHalfOpen)
	e.until = now.Add(dur)
	e.failures = 0
	e.lastKeySet = nil
	e.probeID++
	e.probeStarted = time.Time{}
}

// IsHardOpen reports whether model is currently blocked due to an immediate/permanent-style
// failure (such as HTTP 404 model not found), as opposed to a transient 503 soft cooldown.
func (mb *ModelBreaker) IsHardOpen(model string) bool {
	if mb == nil {
		return false
	}
	key := normalizeModelKey(model)
	if key == "" {
		return false
	}
	mb.mu.Lock()
	defer mb.mu.Unlock()
	e, ok := mb.entries[key]
	if !ok || !e.hardOpen {
		return false
	}
	now := mb.now()
	switch e.state {
	case BreakerCooling:
		return now.Before(e.until)
	case BreakerHalfOpen:
		return mb.probeTimeout <= 0 || e.probeStarted.IsZero() || now.Sub(e.probeStarted) < mb.probeTimeout
	default:
		return false
	}
}

// State returns the current breaker state for model.
func (mb *ModelBreaker) State(model string) ModelBreakerState {
	if mb == nil {
		return BreakerClosed
	}
	key := normalizeModelKey(model)
	mb.mu.Lock()
	defer mb.mu.Unlock()
	e, ok := mb.entries[key]
	if !ok {
		return BreakerClosed
	}
	if e.state == BreakerCooling && !mb.now().Before(e.until) {
		return BreakerHalfOpen
	}
	return e.state
}

// CanAllow reports whether Allow(model) would currently admit a request without mutating state.
func (mb *ModelBreaker) CanAllow(model string) bool {
	if mb == nil {
		return true
	}
	key := normalizeModelKey(model)
	if key == "" {
		return true
	}
	mb.mu.Lock()
	defer mb.mu.Unlock()
	e, ok := mb.entries[key]
	if !ok {
		return true
	}
	now := mb.now()
	switch e.state {
	case BreakerClosed:
		return true
	case BreakerCooling:
		return !now.Before(e.until)
	case BreakerHalfOpen:
		if mb.probeTimeout > 0 && !e.probeStarted.IsZero() && now.Sub(e.probeStarted) >= mb.probeTimeout {
			return true
		}
		return false
	default:
		return true
	}
}

// Reset clears all tracked model breaker states.
func (mb *ModelBreaker) Reset() {
	if mb == nil {
		return
	}
	mb.mu.Lock()
	defer mb.mu.Unlock()
	mb.entries = make(map[string]*modelBreakerEntry)
}

// SetNowFunc overrides the clock function used by the breaker (nil restores time.Now).
func (mb *ModelBreaker) SetNowFunc(fn func() time.Time) {
	if mb == nil {
		return
	}
	mb.mu.Lock()
	defer mb.mu.Unlock()
	if fn == nil {
		mb.now = time.Now
		return
	}
	mb.now = fn
}

func (mb *ModelBreaker) cooldownFor(cycle int) time.Duration {
	if cycle < 1 {
		cycle = 1
	}
	d := mb.baseCD
	for i := 1; i < cycle; i++ {
		d *= 2
		if d >= mb.maxCD {
			return mb.maxCD
		}
	}
	if d > mb.maxCD {
		return mb.maxCD
	}
	return d
}

func (mb *ModelBreaker) evictLocked(now time.Time) {
	cutoff := now.Add(-modelBreakerIdleEvict)
	for k, e := range mb.entries {
		if e.lastFailure.Before(cutoff) && e.state == BreakerClosed {
			delete(mb.entries, k)
		}
	}
	if len(mb.entries) < maxModelBreakerEntries {
		return
	}
	var oldestKey string
	var oldestTime time.Time
	for k, e := range mb.entries {
		if oldestKey == "" || e.lastFailure.Before(oldestTime) {
			oldestKey, oldestTime = k, e.lastFailure
		}
	}
	if oldestKey != "" {
		delete(mb.entries, oldestKey)
	}
}

// IsModelUnavailableStatus reports whether status is a model-scoped failure
// that should count toward the per-model circuit breaker.
// 429 is deliberately excluded (it is per-key quota, not model outage).
func IsModelUnavailableStatus(status int) bool {
	return status == 404 || status == 503
}

// ShouldTripImmediate reports whether a status/body warrants immediate opening
// of the model breaker (404 model not found).
func ShouldTripImmediate(status int, body []byte) bool {
	if status == 404 {
		return true
	}
	if status == 400 {
		lower := strings.ToLower(string(body))
		return strings.Contains(lower, "model") && (strings.Contains(lower, "not found") || strings.Contains(lower, "not supported") || strings.Contains(lower, "does not exist"))
	}
	return false
}
