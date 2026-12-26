package pool

import (
	"context"
	"errors"
	"fmt"
	"log"
	"net/http"
	"net/url"
	"os"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

var (
	ErrNoKeysAvailable  = errors.New("no keys configured in pool")
	ErrAllKeysExhausted = errors.New("all keys are currently in cooldown or dead")
	// ErrPermanentPoolExhausted indicates all configured keys are dead or frozen in daily quota ban,
	// so callers should fail fast with HTTP 429 instead of looping indefinitely.
	ErrPermanentPoolExhausted = errors.New("all configured keys are dead or have exhausted daily quota")
)

const (
	RPMCooldownDuration     = 50 * time.Second
	ShortCooldownDuration   = 5 * time.Second
	NetworkCooldownDuration = 15 * time.Second
	ProxyCooldownDuration   = 30 * time.Second
	maxProxyCooldownEntries = 2048
	minRetryCooldown        = 5 * time.Second
	maxRetryCooldown        = 5 * time.Minute
)

// ModelCooldown holds per-model rate-limit/daily-quota state for a single Slot.
// Google AI Studio enforces RPM/RPD quotas independently per model, so exhausting
// one model on a key must not block other models on that same key.
type ModelCooldown struct {
	Until          time.Time
	DailyBlocked   bool
	Consecutive429 int
	Reason         string
	LastError      string
}

// Slot represents a single Gemini API key deterministically bound to a proxy.
// Key selection is completely stateless: slots are never pinned to sessions or locked in-use.
type Slot struct {
	Index              int
	Key                string
	Proxy              string
	Client             *http.Client
	OrchestratorClient *http.Client
	CooldownUntil      time.Time // Effective slot-wide cooldown (transient / error cooldown)
	ErrorCooldownUntil time.Time // Real error cooldown (429 / 503 / network error)
	DailyBlocked       bool
	Dead               bool
	BanKind            string // "", "cooldown", "daily", "dead"
	BanReason          string
	LastError          string
	Consecutive429     int                       // Consecutive 429 RPM occurrences for exponential backoff (legacy/global)
	ModelCooldowns     map[string]*ModelCooldown // Per-model 429/daily quota cooldowns (keyed by lowercased model ID)
}

// SlotStatus is a JSON-safe snapshot of a slot for the web dashboard.
type SlotStatus struct {
	Index                int    `json:"index"`
	MaskedKey            string `json:"masked_key"`
	Proxy                string `json:"proxy"`
	Status               string `json:"status"` // "alive", "cooldown", "daily_blocked", "dead"
	CooldownUntil        string `json:"cooldown_until,omitempty"`
	CooldownRemainingSec int    `json:"cooldown_remaining_sec,omitempty"`
	BanKind              string `json:"ban_kind,omitempty"` // "", "cooldown", "daily", "dead"
	BanUntil             string `json:"ban_until,omitempty"`
	BanReason            string `json:"ban_reason,omitempty"`
	LastError            string `json:"last_error,omitempty"`
}

// Stats represents aggregated pool metrics for the web dashboard.
type Stats struct {
	TotalKeys     int          `json:"total_keys"`
	LiveKeys      int          `json:"live_keys"`
	FreeKeys      int          `json:"free_keys"`
	CooldownKeys  int          `json:"cooldown_keys"`
	DailyBlocked  int          `json:"daily_blocked"`
	DeadKeys      int          `json:"dead_keys"`
	ActiveProxies int          `json:"active_proxies"`
	TotalRequests int64        `json:"total_requests"`
	Slots         []SlotStatus `json:"slots"`
}

// Pool manages API keys, sticky proxy bindings, and stateless thread-safe round-robin selection.
type Pool struct {
	keysPath    string
	proxiesPath string

	mu             sync.Mutex
	slots          []*Slot
	proxies        []string
	proxyCooldowns map[string]time.Time // proxyURL -> cooldown deadline for dead egresses
	nextIdx        int
	modelBreaker   *ModelBreaker
	waitCh         chan struct{} // closed and replaced on reload or reset-bans to wake cooldown waiters
	totalRequests  atomic.Int64
}

// NewPool initializes a Pool from keys.txt and proxies.txt.
// Missing files are created as empty files so the UI can populate them.
func NewPool(keysPath, proxiesPath string) (*Pool, error) {
	p := &Pool{
		keysPath:       keysPath,
		proxiesPath:    proxiesPath,
		proxyCooldowns: make(map[string]time.Time),
		modelBreaker:   NewModelBreaker(),
		waitCh:         make(chan struct{}),
	}
	if err := p.ensureFile(keysPath); err != nil {
		return nil, err
	}
	if err := p.ensureFile(proxiesPath); err != nil {
		return nil, err
	}
	if err := p.Reload(); err != nil {
		return nil, err
	}
	return p, nil
}

func (p *Pool) ensureFile(path string) error {
	if _, err := os.Stat(path); errors.Is(err, os.ErrNotExist) {
		return os.WriteFile(path, []byte(""), 0600)
	}
	return nil
}

// parseLines splits text into non-empty lines, ignoring blank lines and '#' comments.
func parseLines(raw string) []string {
	lines := strings.Split(raw, "\n")
	out := make([]string, 0, len(lines))
	for _, line := range lines {
		line = strings.TrimSpace(line)
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		out = append(out, line)
	}
	return out
}

// Reload reads keys.txt and proxies.txt from disk and rebuilds the slot list.
func (p *Pool) Reload() error {
	keysRaw, err := os.ReadFile(p.keysPath)
	if err != nil {
		return fmt.Errorf("read %s: %w", p.keysPath, err)
	}
	proxiesRaw, err := os.ReadFile(p.proxiesPath)
	if err != nil {
		return fmt.Errorf("read %s: %w", p.proxiesPath, err)
	}

	keys := parseLines(string(keysRaw))
	proxies := parseLines(string(proxiesRaw))

	slots, err := buildSlots(keys, proxies)
	if err != nil {
		return err
	}

	p.mu.Lock()
	oldSlots := p.slots
	p.preserveStateOnReloadLocked(slots)
	p.slots = slots
	p.proxies = proxies
	p.nextIdx = 0
	p.notifyWaitersLocked()
	p.mu.Unlock()

	closeIdleSlotConnections(oldSlots)
	return nil
}

// SaveAndReload writes new raw contents to keys.txt and proxies.txt and reloads the pool.
func (p *Pool) SaveAndReload(keysText, proxiesText string) error {
	keys := parseLines(keysText)
	proxies := parseLines(proxiesText)

	// Validate proxy URLs before persisting to disk.
	slots, err := buildSlots(keys, proxies)
	if err != nil {
		return err
	}

	if err := os.WriteFile(p.keysPath, []byte(normalizeText(keysText)), 0600); err != nil {
		return fmt.Errorf("write %s: %w", p.keysPath, err)
	}
	if err := os.WriteFile(p.proxiesPath, []byte(normalizeText(proxiesText)), 0600); err != nil {
		return fmt.Errorf("write %s: %w", p.proxiesPath, err)
	}

	p.mu.Lock()
	oldSlots := p.slots
	p.preserveStateOnReloadLocked(slots)
	p.slots = slots
	p.proxies = proxies
	p.nextIdx = 0
	p.notifyWaitersLocked()
	p.mu.Unlock()

	closeIdleSlotConnections(oldSlots)
	return nil
}

func closeIdleSlotConnections(slots []*Slot) {
	if len(slots) == 0 {
		return
	}
	seen := make(map[*http.Client]bool, len(slots)*2)
	for _, s := range slots {
		if s == nil {
			continue
		}
		if s.Client != nil && !seen[s.Client] {
			seen[s.Client] = true
			s.Client.CloseIdleConnections()
		}
		if s.OrchestratorClient != nil && !seen[s.OrchestratorClient] {
			seen[s.OrchestratorClient] = true
			s.OrchestratorClient.CloseIdleConnections()
		}
	}
}

// ModelBreaker returns the pool's shared per-model circuit breaker.
func (p *Pool) ModelBreaker() *ModelBreaker {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.modelBreaker == nil {
		p.modelBreaker = NewModelBreaker()
	}
	return p.modelBreaker
}

// notifyWaitersLocked wakes all goroutines waiting for a cooling slot to become available.
// Callers must hold p.mu.
func (p *Pool) notifyWaitersLocked() {
	if p.waitCh != nil {
		close(p.waitCh)
	}
	p.waitCh = make(chan struct{})
}

func (p *Pool) waiterChan() <-chan struct{} {
	p.mu.Lock()
	if p.waitCh == nil {
		p.waitCh = make(chan struct{})
	}
	ch := p.waitCh
	p.mu.Unlock()
	return ch
}

// preserveStateOnReloadLocked transfers cooldowns, dead flags, and per-model
// cooldowns from old slots to new slots matched by API key (not index).
func (p *Pool) preserveStateOnReloadLocked(newSlots []*Slot) {
	oldByKey := make(map[string]*Slot, len(p.slots))
	for _, os := range p.slots {
		if os == nil || os.Key == "" {
			continue
		}
		oldByKey[os.Key] = os
	}

	for _, ns := range newSlots {
		if ns == nil || ns.Key == "" {
			continue
		}
		if os, ok := oldByKey[ns.Key]; ok {
			ns.CooldownUntil = os.CooldownUntil
			ns.ErrorCooldownUntil = os.ErrorCooldownUntil
			ns.DailyBlocked = os.DailyBlocked
			ns.Dead = os.Dead
			ns.BanKind = os.BanKind
			ns.BanReason = os.BanReason
			ns.LastError = os.LastError
			ns.Consecutive429 = os.Consecutive429
			if len(os.ModelCooldowns) > 0 {
				ns.ModelCooldowns = make(map[string]*ModelCooldown, len(os.ModelCooldowns))
				for m, mc := range os.ModelCooldowns {
					if mc == nil {
						continue
					}
					cp := *mc
					ns.ModelCooldowns[m] = &cp
				}
			}
		}
	}
}

func normalizeText(s string) string {
	s = strings.ReplaceAll(s, "\r\n", "\n")
	if s != "" && !strings.HasSuffix(s, "\n") {
		s += "\n"
	}
	return s
}

func buildSlots(keys, proxies []string) ([]*Slot, error) {
	clientsByProxy := make(map[string]*http.Client)
	orchClientsByProxy := make(map[string]*http.Client)

	for _, proxyAddr := range proxies {
		if proxyAddr == "" {
			continue
		}
		if _, exists := clientsByProxy[proxyAddr]; exists {
			continue
		}
		c, err := NewHTTPClient(proxyAddr)
		if err != nil {
			return nil, err
		}
		oc, err := NewOrchestratorHTTPClient(proxyAddr)
		if err != nil {
			return nil, err
		}
		clientsByProxy[proxyAddr] = c
		orchClientsByProxy[proxyAddr] = oc
	}

	slots := make([]*Slot, 0, len(keys))
	for i, key := range keys {
		proxyAddr := ""
		if len(proxies) > 0 {
			// Sticky IP: deterministic binding of key index to proxy index.
			proxyAddr = proxies[i%len(proxies)]
		}
		var c, oc *http.Client
		if proxyAddr == "" {
			var err error
			c, err = NewHTTPClient("")
			if err != nil {
				return nil, err
			}
			oc, err = NewOrchestratorHTTPClient("")
			if err != nil {
				return nil, err
			}
		} else {
			c = clientsByProxy[proxyAddr]
			oc = orchClientsByProxy[proxyAddr]
		}
		slots = append(slots, &Slot{
			Index:              i,
			Key:                key,
			Proxy:              proxyAddr,
			Client:             c,
			OrchestratorClient: oc,
		})
	}
	return slots, nil
}

// GetRawFiles returns the raw contents of keys.txt and proxies.txt.
func (p *Pool) GetRawFiles() (string, string, error) {
	keysRaw, err := os.ReadFile(p.keysPath)
	if err != nil {
		return "", "", err
	}
	proxiesRaw, err := os.ReadFile(p.proxiesPath)
	if err != nil {
		return "", "", err
	}
	return string(keysRaw), string(proxiesRaw), nil
}

// AcquireSlot picks the next healthy live slot via stateless round-robin rotation.
// If all eligible live slots are temporarily cooling down, it waits until one recovers or ctx is canceled.
func (p *Pool) AcquireSlot(ctx context.Context, excluded map[int]bool) (*Slot, error) {
	return p.AcquireSlotForModel(ctx, "", excluded)
}

// AcquireSlotForModel picks the next available live slot for model using stateless round-robin rotation,
// skipping slots with active global, proxy, or per-model cooldowns.
// Slots are never locked or pinned, so concurrent requests freely distribute across all healthy keys.
func (p *Pool) AcquireSlotForModel(ctx context.Context, model string, excluded map[int]bool) (*Slot, error) {
	timer := time.NewTimer(175 * time.Millisecond)
	defer timer.Stop()

	lastWaitLog := time.Time{}

	for {
		if err := ctx.Err(); err != nil {
			return nil, err
		}

		waitCh := p.waiterChan()
		slot, earliestWake, err := p.trySelectSlotForModel(model, excluded)
		if slot != nil {
			return slot, nil
		}
		if err != nil {
			return nil, err
		}

		if time.Since(lastWaitLog) > 3*time.Second {
			log.Printf("[WAIT] All eligible keys for model=%q are in cooldown, waiting...", model)
			lastWaitLog = time.Now()
		}

		waitDur := 175 * time.Millisecond
		if !earliestWake.IsZero() {
			if rem := time.Until(earliestWake); rem > 0 && rem < waitDur {
				waitDur = rem
			} else if rem <= 0 {
				waitDur = 5 * time.Millisecond
			}
		}

		if !timer.Stop() {
			select {
			case <-timer.C:
			default:
			}
		}
		timer.Reset(waitDur)

		select {
		case <-ctx.Done():
			return nil, ctx.Err()
		case <-waitCh:
		case <-timer.C:
		}
	}
}

// SelectSlotForModel performs an immediate, non-blocking stateless round-robin selection
// among all live keys without an active global, proxy, or per-model cooldown for model.
func (p *Pool) SelectSlotForModel(model string, excluded map[int]bool) (*Slot, error) {
	slot, _, err := p.trySelectSlotForModel(model, excluded)
	if slot != nil {
		return slot, nil
	}
	if err != nil {
		return nil, err
	}
	return nil, ErrAllKeysExhausted
}

// AcquireSlotForModelWithWait picks an available live slot for model, waiting at most maxWait
// ONLY if all eligible slots are in a brief temporary cooldown whose earliest wakeup falls within maxWait.
// If no slot will recover within maxWait (or maxWait <= 0), it returns ErrAllKeysExhausted immediately
// so callers can fail over horizontally to another model in the same tier without stalling.
func (p *Pool) AcquireSlotForModelWithWait(ctx context.Context, model string, excluded map[int]bool, maxWait time.Duration) (*Slot, error) {
	if err := ctx.Err(); err != nil {
		return nil, err
	}

	waitCh := p.waiterChan()
	slot, earliestWake, err := p.trySelectSlotForModel(model, excluded)
	if slot != nil {
		return slot, nil
	}
	if err != nil {
		return nil, err
	}
	if maxWait <= 0 || earliestWake.IsZero() {
		return nil, ErrAllKeysExhausted
	}

	deadline := time.Now().Add(maxWait)
	if earliestWake.After(deadline) {
		return nil, ErrAllKeysExhausted
	}

	var timer *time.Timer
	defer func() {
		if timer != nil {
			timer.Stop()
		}
	}()

	for {
		rem := time.Until(earliestWake)
		if rem <= 0 {
			rem = 5 * time.Millisecond
		}
		if remToDeadline := time.Until(deadline); remToDeadline <= 0 {
			return nil, ErrAllKeysExhausted
		} else if rem > remToDeadline {
			rem = remToDeadline
		}

		if timer == nil {
			timer = time.NewTimer(rem)
		} else {
			if !timer.Stop() {
				select {
				case <-timer.C:
				default:
				}
			}
			timer.Reset(rem)
		}

		select {
		case <-ctx.Done():
			return nil, ctx.Err()
		case <-waitCh:
		case <-timer.C:
		}

		waitCh = p.waiterChan()
		slot, earliestWake, err = p.trySelectSlotForModel(model, excluded)
		if slot != nil {
			return slot, nil
		}
		if err != nil {
			return nil, err
		}
		if earliestWake.IsZero() || earliestWake.After(deadline) || !time.Now().Before(deadline) {
			return nil, ErrAllKeysExhausted
		}
	}
}

// HasEligibleSlotForModel reports (without side effects) whether at least one live, non-excluded
// slot is currently available for model or will exit temporary cooldown within maxWait.
func (p *Pool) HasEligibleSlotForModel(model string, excluded map[int]bool, maxWait time.Duration) bool {
	p.mu.Lock()
	defer p.mu.Unlock()

	if len(p.slots) == 0 {
		return false
	}

	now := time.Now()
	normModel := normalizeModelKey(model)
	for _, slot := range p.slots {
		if slot.Dead {
			continue
		}
		if excluded != nil && excluded[slot.Index] {
			continue
		}
		if p.isSlotDailyBlockedForModelLocked(slot, normModel, now) {
			continue
		}
		cdUntil := p.slotUnavailableUntilForModelLocked(slot, normModel, now)
		if !now.Before(cdUntil) {
			return true
		}
		if maxWait > 0 && cdUntil.Sub(now) <= maxWait {
			return true
		}
	}
	return false
}

// NextSlot picks the next available live slot using non-blocking stateless round-robin.
func (p *Pool) NextSlot() (*Slot, error) {
	return p.SelectSlotForModel("", nil)
}

// NextSlotExcluding picks the next available live slot not in the excluded index set.
func (p *Pool) NextSlotExcluding(excluded map[int]bool) (*Slot, error) {
	return p.SelectSlotForModel("", excluded)
}

func (p *Pool) trySelectSlotForModel(model string, excluded map[int]bool) (*Slot, time.Time, error) {
	p.mu.Lock()
	defer p.mu.Unlock()

	n := len(p.slots)
	if n == 0 {
		return nil, time.Time{}, ErrNoKeysAvailable
	}

	now := time.Now()
	normModel := normalizeModelKey(model)
	liveCount := 0
	dailyBlockedCount := 0
	eligibleCount := 0
	var earliestWake time.Time

	for i := 0; i < n; i++ {
		idx := (p.nextIdx + i) % n
		slot := p.slots[idx]

		if slot.Dead {
			continue
		}
		liveCount++
		dailyBlocked := p.isSlotDailyBlockedForModelLocked(slot, normModel, now)
		if dailyBlocked {
			dailyBlockedCount++
		}

		if excluded != nil && excluded[slot.Index] {
			continue
		}
		eligibleCount++

		cdUntil := p.slotUnavailableUntilForModelLocked(slot, normModel, now)
		if now.Before(cdUntil) {
			if !dailyBlocked && (earliestWake.IsZero() || cdUntil.Before(earliestWake)) {
				earliestWake = cdUntil
			}
			continue
		}

		p.clearExpiredDailyFlagLocked(slot, normModel, now)
		p.nextIdx = (idx + 1) % n
		p.totalRequests.Add(1)
		return slot, time.Time{}, nil
	}

	if liveCount == 0 || dailyBlockedCount == liveCount {
		return nil, time.Time{}, fmt.Errorf("%w: %w", ErrAllKeysExhausted, ErrPermanentPoolExhausted)
	}
	if eligibleCount == 0 || earliestWake.IsZero() {
		return nil, time.Time{}, ErrAllKeysExhausted
	}
	return nil, earliestWake, nil
}

// MarkTransientCooldown applies a brief transient pause (e.g. 200ms after HTTP 500/502/504)
// without incrementing 429 counters or marking the slot permanently banned.
func (p *Pool) MarkTransientCooldown(slot *Slot, cooldown time.Duration) {
	if slot == nil || cooldown <= 0 {
		return
	}
	p.mu.Lock()
	defer p.mu.Unlock()

	until := time.Now().Add(cooldown)
	if until.After(slot.CooldownUntil) {
		slot.CooldownUntil = until
	}
}

// NextDailyResetUTC returns the next occurrence of 08:05 UTC.
func NextDailyResetUTC(now time.Time) time.Time {
	utc := now.UTC()
	target := time.Date(utc.Year(), utc.Month(), utc.Day(), 8, 5, 0, 0, time.UTC)
	if !utc.Before(target) {
		target = target.Add(24 * time.Hour)
	}
	return target
}

// CooldownInfo is a lock-safe snapshot of the cooldown applied to a slot. Callers must use it
// instead of reading Slot fields directly (those are guarded by Pool.mu).
type CooldownInfo struct {
	Daily bool
	Until time.Time
}

// Handle429Ex classifies HTTP 429 response, logs exact details, and applies smart cooldown/ban.
// It accepts optional http.Header (or nil) and returns a snapshot of the applied cooldown.
func (p *Pool) Handle429Ex(slot *Slot, header http.Header, body []byte) CooldownInfo {
	return p.Handle429ForModel(slot, "", header, body)
}

// Handle429ForModel classifies HTTP 429 and applies cooldown either per-model (when model != "")
// or globally on the slot (when model == ""). Adds ±15% jitter to prevent thundering herd wakeups.
func (p *Pool) Handle429ForModel(slot *Slot, model string, header http.Header, body []byte) CooldownInfo {
	if slot == nil {
		return CooldownInfo{}
	}
	p.mu.Lock()
	defer p.mu.Unlock()

	now := time.Now()
	normModel := normalizeModelKey(model)

	consec := slot.Consecutive429
	if normModel != "" && slot.ModelCooldowns != nil {
		if mc := slot.ModelCooldowns[normModel]; mc != nil {
			consec = mc.Consecutive429
		} else {
			consec = 0
		}
	} else if normModel != "" {
		consec = 0
	}

	res := Classify429(header, body, consec, now)

	// Per-model path: do not poison the entire key for other models.
	if normModel != "" {
		if slot.ModelCooldowns == nil {
			slot.ModelCooldowns = make(map[string]*ModelCooldown)
		}
		mc := slot.ModelCooldowns[normModel]
		if mc == nil {
			mc = &ModelCooldown{}
			slot.ModelCooldowns[normModel] = mc
		}
		if res.Kind == RateLimitDaily {
			mc.DailyBlocked = true
			mc.Until = res.DailyResetAt
			mc.Reason = res.Reason
			mc.LastError = fmt.Sprintf("429 daily quota exhausted on %s (frozen until %s UTC): %s", normModel, res.DailyResetAt.Format("15:04"), res.Reason)
			slot.LastError = mc.LastError
			log.Printf("[429 BAN] Slot #%d (%s) model=%s: DAILY QUOTA EXHAUSTED | Until: %s UTC | Reason: %s | Body: %s",
				slot.Index, maskKey(slot.Key), normModel, res.DailyResetAt.Format("15:04"), res.Reason, res.Snippet)
			return CooldownInfo{Daily: true, Until: mc.Until}
		}
		mc.DailyBlocked = false
		mc.Consecutive429++
		cooldown := ApplyCooldownJitter(res.Cooldown)
		until := now.Add(cooldown)
		mc.Until = until
		mc.Reason = res.Reason
		mc.LastError = fmt.Sprintf("429 RPM/TPM rate limit on %s (cooldown %s): %s", normModel, cooldown.Round(time.Second), res.Reason)
		slot.LastError = mc.LastError
		log.Printf("[429 COOLDOWN] Slot #%d (%s) model=%s: SHORT COOLDOWN (%s) | Step: %d | Retry-After: %q | Reason: %s | Body: %s",
			slot.Index, maskKey(slot.Key), normModel, cooldown.Round(time.Second), mc.Consecutive429, res.RetryAfter, res.Reason, res.Snippet)
		return CooldownInfo{Until: until}
	}

	if res.Kind == RateLimitDaily {
		slot.DailyBlocked = true
		slot.BanKind = "daily"
		slot.BanReason = res.Reason
		slot.ErrorCooldownUntil = res.DailyResetAt
		slot.CooldownUntil = res.DailyResetAt
		slot.LastError = fmt.Sprintf("429 daily quota exhausted (frozen until %s UTC): %s", res.DailyResetAt.Format("15:04"), res.Reason)
		log.Printf("[429 BAN] Slot #%d (%s): DAILY QUOTA EXHAUSTED | Until: %s UTC | Reason: %s | Body: %s",
			slot.Index, maskKey(slot.Key), res.DailyResetAt.Format("15:04"), res.Reason, res.Snippet)
		return CooldownInfo{Daily: true, Until: slot.CooldownUntil}
	}
	slot.DailyBlocked = false
	slot.BanKind = "cooldown"
	slot.BanReason = res.Reason
	slot.Consecutive429++
	cooldown := ApplyCooldownJitter(res.Cooldown)
	until := now.Add(cooldown)
	slot.ErrorCooldownUntil = until
	slot.CooldownUntil = until
	slot.LastError = fmt.Sprintf("429 RPM/TPM rate limit (cooldown %s): %s", cooldown.Round(time.Second), res.Reason)
	log.Printf("[429 COOLDOWN] Slot #%d (%s): SHORT COOLDOWN (%s) | Step: %d | Retry-After: %q | Reason: %s | Body: %s",
		slot.Index, maskKey(slot.Key), cooldown.Round(time.Second), slot.Consecutive429, res.RetryAfter, res.Reason, res.Snippet)
	return CooldownInfo{Until: until}
}

// Handle429 is a backward-compatible wrapper without headers.
func (p *Pool) Handle429(slot *Slot, body []byte) {
	p.Handle429Ex(slot, nil, body)
}

// MarkShortCooldown puts a slot into a brief cooldown (ShortCooldownDuration) on 503 / 423 errors.
func (p *Pool) MarkShortCooldown(slot *Slot, status int, msg string) {
	if slot == nil {
		return
	}
	p.mu.Lock()
	defer p.mu.Unlock()
	until := time.Now().Add(ShortCooldownDuration)
	if until.After(slot.ErrorCooldownUntil) {
		slot.ErrorCooldownUntil = until
	}
	if until.After(slot.CooldownUntil) {
		slot.CooldownUntil = until
	}
	slot.BanKind = "cooldown"
	slot.BanReason = fmt.Sprintf("HTTP %d", status)
	slot.LastError = fmt.Sprintf("HTTP %d: %s (cooldown %s)", status, msg, ShortCooldownDuration)
}

// MarkShortCooldownForModel puts a slot into a brief per-model cooldown (ShortCooldownDuration) on 503/423 errors
// so a single overloaded model does not block horizontal failover to a same-tier neighbor on the same key.
// When model is empty, it falls back to the slot-wide MarkShortCooldown.
func (p *Pool) MarkShortCooldownForModel(slot *Slot, model string, status int, msg string) {
	if slot == nil {
		return
	}
	normModel := normalizeModelKey(model)
	if normModel == "" {
		p.MarkShortCooldown(slot, status, msg)
		return
	}
	p.mu.Lock()
	defer p.mu.Unlock()
	if slot.ModelCooldowns == nil {
		slot.ModelCooldowns = make(map[string]*ModelCooldown)
	}
	mc := slot.ModelCooldowns[normModel]
	if mc == nil {
		mc = &ModelCooldown{}
		slot.ModelCooldowns[normModel] = mc
	}
	until := time.Now().Add(ShortCooldownDuration)
	if until.After(mc.Until) {
		mc.Until = until
	}
	mc.Reason = fmt.Sprintf("HTTP %d", status)
	mc.LastError = fmt.Sprintf("HTTP %d on %s: %s (cooldown %s)", status, normModel, msg, ShortCooldownDuration)
	slot.LastError = mc.LastError
}

// MarkDead permanently marks a key as dead (e.g., 400/403 invalid key) until pool reload or re-check.
func (p *Pool) MarkDead(slot *Slot, reason string) {
	p.mu.Lock()
	defer p.mu.Unlock()
	slot.Dead = true
	slot.DailyBlocked = false
	slot.BanKind = "dead"
	slot.BanReason = reason
	slot.LastError = reason
}

// MarkNetworkError puts a slot into a brief cooldown after a proxy/network failure
// and purges idle pooled connections so poisoned sockets are not reused.
func (p *Pool) MarkNetworkError(slot *Slot, err error) {
	if slot == nil {
		return
	}
	p.mu.Lock()
	until := time.Now().Add(NetworkCooldownDuration)
	if until.After(slot.ErrorCooldownUntil) {
		slot.ErrorCooldownUntil = until
	}
	if until.After(slot.CooldownUntil) {
		slot.CooldownUntil = until
	}
	if !slot.Dead && !slot.DailyBlocked {
		slot.BanKind = "cooldown"
	}
	if err != nil {
		slot.BanReason = err.Error()
		slot.LastError = err.Error()
	} else {
		slot.BanReason = "network error"
	}
	c := slot.Client
	oc := slot.OrchestratorClient
	p.mu.Unlock()

	if c != nil {
		c.CloseIdleConnections()
	}
	if oc != nil {
		oc.CloseIdleConnections()
	}
}

// MarkHeaderTimeout applies a cooldown only to this slot after an upstream response-header
// timeout (e.g. a slow thinking request). Unlike MarkNetworkError, it does NOT park the
// shared proxy and does NOT close idle connections used by other slots on the same proxy.
func (p *Pool) MarkHeaderTimeout(slot *Slot, err error) {
	if slot == nil {
		return
	}
	p.mu.Lock()
	until := time.Now().Add(NetworkCooldownDuration)
	if until.After(slot.ErrorCooldownUntil) {
		slot.ErrorCooldownUntil = until
	}
	if until.After(slot.CooldownUntil) {
		slot.CooldownUntil = until
	}
	slot.BanKind = "cooldown"
	if err != nil {
		slot.BanReason = err.Error()
		slot.LastError = err.Error()
	} else {
		slot.BanReason = "upstream header timeout"
		slot.LastError = "upstream header timeout"
	}
	p.mu.Unlock()
}

// MarkHeaderTimeoutForModel applies a per-model cooldown after an upstream response-header timeout
// so a stalled model does not prevent horizontal failover to a same-tier neighbor on the same key.
// When model is empty, it falls back to MarkHeaderTimeout.
func (p *Pool) MarkHeaderTimeoutForModel(slot *Slot, model string, err error) {
	if slot == nil {
		return
	}
	normModel := normalizeModelKey(model)
	if normModel == "" {
		p.MarkHeaderTimeout(slot, err)
		return
	}
	p.mu.Lock()
	defer p.mu.Unlock()
	if slot.ModelCooldowns == nil {
		slot.ModelCooldowns = make(map[string]*ModelCooldown)
	}
	mc := slot.ModelCooldowns[normModel]
	if mc == nil {
		mc = &ModelCooldown{}
		slot.ModelCooldowns[normModel] = mc
	}
	until := time.Now().Add(NetworkCooldownDuration)
	if until.After(mc.Until) {
		mc.Until = until
	}
	reason := "upstream header timeout"
	if err != nil {
		reason = err.Error()
	}
	mc.Reason = reason
	mc.LastError = fmt.Sprintf("header timeout on %s: %s", normModel, reason)
	slot.LastError = mc.LastError
}

// MarkProxyError records a transport/dial failure for a slot's proxy so every slot sharing
// that dead proxy skips it until ProxyCooldownDuration elapses. The cooldown window is only
// extended, never shortened, so concurrent failures cannot race the deadline backwards.
func (p *Pool) MarkProxyError(slot *Slot, err error) {
	if slot == nil {
		return
	}
	p.MarkNetworkError(slot, err)

	p.mu.Lock()
	proxyURL := strings.TrimSpace(slot.Proxy)
	if proxyURL != "" {
		p.parkProxyCoolingLocked(proxyURL, ProxyCooldownDuration, time.Now())
	}
	p.mu.Unlock()
}

func (p *Pool) parkProxyCoolingLocked(proxyURL string, d time.Duration, now time.Time) {
	if proxyURL == "" || d <= 0 {
		return
	}
	if p.proxyCooldowns == nil {
		p.proxyCooldowns = make(map[string]time.Time)
	}
	until := now.Add(d)
	if cur, ok := p.proxyCooldowns[proxyURL]; ok && cur.After(until) {
		return
	}
	if len(p.proxyCooldowns) >= maxProxyCooldownEntries {
		for k, exp := range p.proxyCooldowns {
			if !now.Before(exp) {
				delete(p.proxyCooldowns, k)
			}
		}
		if len(p.proxyCooldowns) >= maxProxyCooldownEntries {
			var oldestKey string
			var oldestTime time.Time
			for k, exp := range p.proxyCooldowns {
				if oldestKey == "" || exp.Before(oldestTime) {
					oldestKey, oldestTime = k, exp
				}
			}
			if oldestKey != "" {
				delete(p.proxyCooldowns, oldestKey)
			}
		}
	}
	p.proxyCooldowns[proxyURL] = until
}

func (p *Pool) proxyCooldownUntilLocked(proxyURL string, now time.Time) time.Time {
	if proxyURL == "" || len(p.proxyCooldowns) == 0 {
		return time.Time{}
	}
	until, ok := p.proxyCooldowns[proxyURL]
	if !ok {
		return time.Time{}
	}
	if !now.Before(until) {
		delete(p.proxyCooldowns, proxyURL)
		return time.Time{}
	}
	return until
}

func (p *Pool) isProxyCoolingLocked(proxyURL string, now time.Time) bool {
	return !p.proxyCooldownUntilLocked(proxyURL, now).IsZero()
}

// IsProxyCooling reports whether proxyURL is currently parked in cooldown.
func (p *Pool) IsProxyCooling(proxyURL string) bool {
	p.mu.Lock()
	defer p.mu.Unlock()
	return p.isProxyCoolingLocked(strings.TrimSpace(proxyURL), time.Now())
}

func normalizeModelKey(model string) string {
	return strings.ToLower(strings.TrimPrefix(strings.TrimSpace(model), "models/"))
}

func (p *Pool) slotCooldownUntilLocked(s *Slot) time.Time {
	t := s.CooldownUntil
	if s.ErrorCooldownUntil.After(t) {
		t = s.ErrorCooldownUntil
	}
	return t
}

func (p *Pool) isSlotDailyBlockedForModelLocked(slot *Slot, normModel string, now time.Time) bool {
	if slot.DailyBlocked && now.Before(slot.ErrorCooldownUntil) {
		return true
	}
	if normModel != "" && slot.ModelCooldowns != nil {
		if mc := slot.ModelCooldowns[normModel]; mc != nil && mc.DailyBlocked && now.Before(mc.Until) {
			return true
		}
	}
	return false
}

func (p *Pool) slotUnavailableUntilForModelLocked(slot *Slot, normModel string, now time.Time) time.Time {
	var until time.Time
	if cd := p.slotCooldownUntilLocked(slot); now.Before(cd) {
		until = cd
	}
	if proxyUntil := p.proxyCooldownUntilLocked(slot.Proxy, now); now.Before(proxyUntil) && proxyUntil.After(until) {
		until = proxyUntil
	}
	if normModel != "" && slot.ModelCooldowns != nil {
		if mc := slot.ModelCooldowns[normModel]; mc != nil && now.Before(mc.Until) && mc.Until.After(until) {
			until = mc.Until
		}
	}
	return until
}

func (p *Pool) clearExpiredDailyFlagLocked(slot *Slot, normModel string, now time.Time) {
	if slot.DailyBlocked && !now.Before(slot.ErrorCooldownUntil) {
		slot.DailyBlocked = false
	}
	if !slot.Dead && !slot.DailyBlocked && !now.Before(p.slotCooldownUntilLocked(slot)) {
		slot.BanKind = ""
		slot.BanReason = ""
	}
	if normModel != "" && slot.ModelCooldowns != nil {
		if mc := slot.ModelCooldowns[normModel]; mc != nil && mc.DailyBlocked && !now.Before(mc.Until) {
			mc.DailyBlocked = false
		}
	}
}

// MarkSuccess clears LastError and consecutive 429 count for a slot after a successful request without
// modifying other fields (or touching a slot already marked dead).
func (p *Pool) MarkSuccess(slot *Slot) {
	p.MarkSuccessForModel(slot, "")
}

// MarkSuccessForModel clears LastError and consecutive 429 counter for the slot and,
// when model != "", for that specific model's cooldown entry as well.
func (p *Pool) MarkSuccessForModel(slot *Slot, model string) {
	if slot == nil {
		return
	}
	p.mu.Lock()
	defer p.mu.Unlock()
	if slot.Dead {
		return
	}
	now := time.Now()
	slot.Consecutive429 = 0
	slot.LastError = ""
	if !slot.DailyBlocked && !now.Before(p.slotCooldownUntilLocked(slot)) {
		slot.BanKind = ""
		slot.BanReason = ""
	}
	if normModel := normalizeModelKey(model); normModel != "" && slot.ModelCooldowns != nil {
		if mc := slot.ModelCooldowns[normModel]; mc != nil {
			mc.Consecutive429 = 0
			mc.LastError = ""
			if !mc.DailyBlocked && !now.Before(mc.Until) {
				delete(slot.ModelCooldowns, normModel)
			}
		}
	}
}

// MarkAlive resets error/cooldown/dead flags for a slot.
func (p *Pool) MarkAlive(slot *Slot) {
	p.mu.Lock()
	defer p.mu.Unlock()
	slot.Dead = false
	slot.DailyBlocked = false
	slot.BanKind = ""
	slot.BanReason = ""
	slot.Consecutive429 = 0
	slot.CooldownUntil = time.Time{}
	slot.ErrorCooldownUntil = time.Time{}
	slot.ModelCooldowns = nil
	slot.LastError = ""
}

// ResetBans clears all cooldowns, daily blocks, and dead flags for all slots in memory.
func (p *Pool) ResetBans() int {
	p.mu.Lock()
	defer p.mu.Unlock()

	resetCount := 0
	now := time.Now()
	for _, slot := range p.slots {
		hadActiveState := slot.DailyBlocked || slot.Dead || slot.Consecutive429 > 0 ||
			now.Before(slot.CooldownUntil) || now.Before(slot.ErrorCooldownUntil)
		if !hadActiveState && len(slot.ModelCooldowns) > 0 {
			for _, mc := range slot.ModelCooldowns {
				if mc != nil && (mc.DailyBlocked || mc.Consecutive429 > 0 || now.Before(mc.Until)) {
					hadActiveState = true
					break
				}
			}
		}
		if hadActiveState {
			resetCount++
		}
		slot.Dead = false
		slot.DailyBlocked = false
		slot.BanKind = ""
		slot.BanReason = ""
		slot.Consecutive429 = 0
		slot.CooldownUntil = time.Time{}
		slot.ErrorCooldownUntil = time.Time{}
		slot.ModelCooldowns = nil
		slot.LastError = ""
	}
	p.proxyCooldowns = make(map[string]time.Time)
	if p.modelBreaker != nil {
		p.modelBreaker.Reset()
	}
	p.notifyWaitersLocked()
	log.Printf("[RESET BANS] Reset %d slots out of %d", resetCount, len(p.slots))
	return resetCount
}

// SnapshotSlots returns a copy of the current slot slice for concurrent operations like CheckAll.
func (p *Pool) SnapshotSlots() []*Slot {
	p.mu.Lock()
	defer p.mu.Unlock()
	cp := make([]*Slot, len(p.slots))
	copy(cp, p.slots)
	return cp
}

// Stats returns aggregated metrics and per-slot status for the web UI.
func (p *Pool) Stats() Stats {
	p.mu.Lock()
	defer p.mu.Unlock()

	now := time.Now()
	st := Stats{
		TotalKeys:     len(p.slots),
		ActiveProxies: len(p.proxies),
		TotalRequests: p.totalRequests.Load(),
		Slots:         make([]SlotStatus, 0, len(p.slots)),
	}

	for _, s := range p.slots {
		status := "alive"
		cooldownStr := ""

		errCooling := now.Before(s.ErrorCooldownUntil)
		anyCooling := now.Before(p.slotCooldownUntilLocked(s))
		var modelCoolingUntil time.Time
		var modelDailyBlocked bool
		var modelBanReason string
		if len(s.ModelCooldowns) > 0 {
			for _, mc := range s.ModelCooldowns {
				if mc != nil && now.Before(mc.Until) {
					if mc.Until.After(modelCoolingUntil) {
						modelCoolingUntil = mc.Until
						modelBanReason = mc.Reason
						if modelBanReason == "" {
							modelBanReason = mc.LastError
						}
					}
					if mc.DailyBlocked {
						modelDailyBlocked = true
					}
				}
			}
		}
		proxyUntil := p.proxyCooldownUntilLocked(s.Proxy, now)
		if !proxyUntil.IsZero() {
			errCooling = true
			anyCooling = true
		}
		if !errCooling && !modelCoolingUntil.IsZero() {
			errCooling = true
		}
		if !modelCoolingUntil.IsZero() && !anyCooling {
			anyCooling = true
		}

		var cooldownRemainingSec int
		if anyCooling {
			cdUntil := p.slotCooldownUntilLocked(s)
			if proxyUntil.After(cdUntil) {
				cdUntil = proxyUntil
			}
			if modelCoolingUntil.After(cdUntil) {
				cdUntil = modelCoolingUntil
			}
			cooldownStr = cdUntil.UTC().Format(time.RFC3339)
			rem := int(cdUntil.Sub(now).Seconds())
			if rem < 0 {
				rem = 0
			}
			cooldownRemainingSec = rem
		}

		switch {
		case s.Dead:
			status = "dead"
			st.DeadKeys++
		case errCooling || anyCooling:
			if s.DailyBlocked || modelDailyBlocked {
				status = "daily_blocked"
				st.DailyBlocked++
			} else {
				status = "cooldown"
				st.CooldownKeys++
			}
		default:
			st.LiveKeys++
			st.FreeKeys++
		}

		var banKind, banUntil, banReason string
		if s.Dead {
			banKind = "dead"
			banReason = s.BanReason
			if banReason == "" {
				banReason = s.LastError
			}
		} else if errCooling || anyCooling {
			if s.DailyBlocked || modelDailyBlocked {
				banKind = "daily"
			} else {
				banKind = "cooldown"
			}
			banUntil = cooldownStr
			if now.Before(p.slotCooldownUntilLocked(s)) && s.BanReason != "" {
				banReason = s.BanReason
			}
			if banReason == "" && modelBanReason != "" {
				banReason = modelBanReason
			}
			if banReason == "" && !proxyUntil.IsZero() {
				banReason = "proxy cooldown"
			}
			if banReason == "" {
				banReason = s.LastError
			}
		}

		st.Slots = append(st.Slots, SlotStatus{
			Index:                s.Index,
			MaskedKey:            maskKey(s.Key),
			Proxy:                MaskProxy(s.Proxy),
			Status:               status,
			CooldownUntil:        cooldownStr,
			CooldownRemainingSec: cooldownRemainingSec,
			BanKind:              banKind,
			BanUntil:             banUntil,
			BanReason:            banReason,
			LastError:            s.LastError,
		})
	}

	return st
}

// MaskProxy masks user/password credentials in a proxy URL, preserving scheme and host:port.
func MaskProxy(raw string) string {
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return ""
	}
	u, err := url.Parse(raw)
	if err != nil {
		return "***"
	}
	if u.User == nil {
		return raw
	}
	_, hasPass := u.User.Password()
	creds := "***"
	if hasPass {
		creds = "***:***"
	}
	var b strings.Builder
	if u.Scheme != "" {
		b.WriteString(u.Scheme)
		b.WriteString("://")
	}
	b.WriteString(creds)
	b.WriteByte('@')
	b.WriteString(u.Host)
	if path := u.EscapedPath(); path != "" {
		b.WriteString(path)
	}
	if u.RawQuery != "" {
		b.WriteByte('?')
		b.WriteString(u.RawQuery)
	}
	if u.Fragment != "" {
		b.WriteByte('#')
		b.WriteString(u.Fragment)
	}
	return b.String()
}

// MaskKey returns a masked representation of an API key safe for logs and JSON responses.
func MaskKey(k string) string {
	return maskKey(k)
}

func maskKey(k string) string {
	if len(k) <= 10 {
		return "***"
	}
	return k[:6] + "..." + k[len(k)-4:]
}
