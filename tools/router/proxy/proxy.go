package proxy

import (
	"bufio"
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log"
	"math/rand/v2"
	"net"
	"net/http"
	"os"
	"strings"
	"sync/atomic"
	"syscall"
	"time"

	"gemini-router/pool"
)

const (
	geminiBaseURL            = "https://generativelanguage.googleapis.com"
	streamingHeaderTimeout   = 180 * time.Second
	flashRetryHeaderTimeout  = 60 * time.Second
	defaultRetryBudget       = 5 * time.Minute
	defaultMaxTierRounds     = 4
	defaultSingleModelRounds = 4
	default503Backoff        = 1500 * time.Millisecond
	max503Backoff            = 5 * time.Second
	default429Backoff        = 500 * time.Millisecond
	max429Backoff            = 2 * time.Second
	defaultTransientSlotWait = 500 * time.Millisecond
	maxDeadKeyRetries        = 20
	maxInitialSSEPeekLines   = 16
	maxInitialSSEPeekBytes   = 64 * 1024
)

// TierExhaustedError is returned when every model in an isolated tier failed
// without an upstream HTTP error response (e.g. timeouts, network failures, or open breakers).
type TierExhaustedError struct {
	Tier   string
	Models []string
	Status int
	Msg    string
	Cause  error
}

func (e *TierExhaustedError) Error() string {
	if e == nil {
		return "tier exhausted"
	}
	if e.Msg != "" {
		return e.Msg
	}
	if e.Cause != nil {
		return fmt.Sprintf("tier %q exhausted (%v): %v", e.Tier, e.Models, e.Cause)
	}
	return fmt.Sprintf("tier %q exhausted (%v)", e.Tier, e.Models)
}

func (e *TierExhaustedError) Unwrap() error {
	if e == nil {
		return nil
	}
	return e.Cause
}

// isDialOrProxyError reports whether err is a transport/dial/proxy failure (as opposed to
// an upstream response-header timeout on a slow thinking request).
func isDialOrProxyError(err error) bool {
	if err == nil {
		return false
	}
	var opErr *net.OpError
	if errors.As(err, &opErr) && opErr.Op == "dial" {
		return true
	}
	if errors.Is(err, syscall.ECONNREFUSED) || errors.Is(err, syscall.ENETUNREACH) || errors.Is(err, syscall.EHOSTUNREACH) {
		return true
	}
	msg := strings.ToLower(err.Error())
	return strings.Contains(msg, "proxyconnect") ||
		strings.Contains(msg, "socks") ||
		strings.Contains(msg, "connection refused") ||
		strings.Contains(msg, "no such host") ||
		strings.Contains(msg, "network is unreachable")
}

func isTimeoutError(err error) bool {
	if err == nil {
		return false
	}
	if errors.Is(err, context.DeadlineExceeded) {
		return true
	}
	var netErr net.Error
	if errors.As(err, &netErr) && netErr.Timeout() {
		return true
	}
	msg := strings.ToLower(err.Error())
	return strings.Contains(msg, "timeout") || strings.Contains(msg, "deadline exceeded")
}

// Handler routes native Gemini (/v1beta/) and OpenAI-compatible (/v1/) requests through the pool.
type Handler struct {
	Pool    *pool.Pool
	routing routingState
	// UpstreamBaseURL overrides geminiBaseURL when non-empty (defaults to GEMINI_BASE_URL env or Google API).
	UpstreamBaseURL string
	// AttemptHeaderTimeout overrides per-attempt upstream header wait when > 0 (primarily for tests).
	AttemptHeaderTimeout time.Duration
	// StreamIdleTimeout overrides DefaultStreamIdleTimeout (180s) for open SSE streams when > 0.
	StreamIdleTimeout time.Duration
	// TierRetryBackoff overrides the short backoff before a subsequent horizontal retry round when > 0.
	TierRetryBackoff time.Duration
}

// NewHandler creates a new proxy Handler backed by the given Pool.
func NewHandler(p *pool.Pool) *Handler {
	return &Handler{
		Pool:            p,
		routing:         defaultRoutingState(),
		UpstreamBaseURL: strings.TrimRight(strings.TrimSpace(os.Getenv("GEMINI_BASE_URL")), "/"),
	}
}

func (h *Handler) upstreamBaseURL() string {
	if h != nil && h.UpstreamBaseURL != "" {
		return strings.TrimRight(h.UpstreamBaseURL, "/")
	}
	return geminiBaseURL
}

func replaceModel(s string) string {
	chain := FallbackChain(s)
	if len(chain) <= 1 {
		return chain[0]
	}
	return chain[1]
}

func setModelInPath(path, targetModel string) string {
	if targetModel == "" {
		return path
	}
	idx := strings.Index(path, "/models/")
	if idx < 0 {
		return path
	}
	prefix := path[:idx+len("/models/")]
	rest := path[idx+len("/models/"):]

	var suffix string
	if colonIdx := strings.IndexByte(rest, ':'); colonIdx >= 0 {
		suffix = rest[colonIdx:]
	} else if slashIdx := strings.IndexByte(rest, '/'); slashIdx >= 0 {
		suffix = rest[slashIdx:]
	}

	return prefix + targetModel + suffix
}

func replaceModelInPath(path string, steps int) string {
	idx := strings.Index(path, "/models/")
	if idx < 0 {
		return path
	}
	rest := path[idx+len("/models/"):]

	var model string
	if colonIdx := strings.IndexByte(rest, ':'); colonIdx >= 0 {
		model = rest[:colonIdx]
	} else if slashIdx := strings.IndexByte(rest, '/'); slashIdx >= 0 {
		model = rest[:slashIdx]
	} else {
		model = rest
	}

	newModel := ModelAtFallbackStep(model, steps)
	return setModelInPath(path, newModel)
}

func (h *Handler) baseBackoffDuration(round int, status int) time.Duration {
	if round <= 0 {
		return 0
	}
	if status != http.StatusServiceUnavailable && status != http.StatusTooManyRequests && status != http.StatusLocked {
		return 0
	}
	if h != nil && h.TierRetryBackoff > 0 {
		return h.TierRetryBackoff
	}
	switch status {
	case http.StatusServiceUnavailable, http.StatusLocked:
		// Exponential backoff for 503 waves: 1.5s -> 3s -> 5s (capped).
		base := default503Backoff
		for i := 1; i < round; i++ {
			base *= 2
			if base >= max503Backoff {
				return max503Backoff
			}
		}
		if base > max503Backoff {
			return max503Backoff
		}
		return base
	default: // 429
		base := default429Backoff * time.Duration(round)
		if base > max429Backoff {
			return max429Backoff
		}
		return base
	}
}

func (h *Handler) retryBackoffDuration(round int, status int) time.Duration {
	base := h.baseBackoffDuration(round, status)
	if base <= 0 {
		return 0
	}
	if h != nil && h.TierRetryBackoff > 0 {
		return base
	}
	// ±20% jitter
	factor := 0.8 + rand.Float64()*0.4
	return time.Duration(float64(base) * factor)
}

func (h *Handler) headerTimeoutForAttempt(req *http.Request, activeModel string, attemptNum int) time.Duration {
	if h.AttemptHeaderTimeout > 0 {
		return h.AttemptHeaderTimeout
	}
	if pool.HasCustomResponseHeaderTimeout() {
		return pool.ResponseHeaderTimeout()
	}
	if req != nil && req.URL != nil && strings.Contains(req.URL.Path, ":streamGenerateContent") {
		return streamingHeaderTimeout
	}
	// Non-streaming (:generateContent): thinking models (helium / hydrogen / flash 3.6/3.8/3)
	// only send HTTP headers after thinking completes, so never squeeze their header budget below
	// the transport ceiling (3m); HTTP/2 PING health checks handle dead sockets separately.
	base, _ := ParseModelAndEffort(activeModel)
	switch base {
	case ModelHelium, "gemini-4-helium", ModelHydrogen, ModelFlash38, ModelFlash36, ModelFlash3:
		return 0 // use transport DefaultResponseHeaderTimeout (3m)
	default:
		if attemptNum >= 2 {
			return flashRetryHeaderTimeout
		}
		return 0
	}
}

type attemptFailure struct {
	hasFailure   bool
	resp         *http.Response
	slot         *pool.Slot
	slotIndex    int
	status       int
	err          error
	model        string
	reason       string
	needsBackoff bool
}

func buildBufferedErrorResponse(orig *http.Response, req *http.Request, status int, header http.Header, body []byte) *http.Response {
	clonedHeader := make(http.Header)
	if header != nil {
		clonedHeader = header.Clone()
	}
	if clonedHeader.Get("Content-Type") == "" {
		clonedHeader.Set("Content-Type", "application/json")
	}
	proto := "HTTP/1.1"
	protoMajor, protoMinor := 1, 1
	if orig != nil {
		if orig.Proto != "" {
			proto = orig.Proto
			protoMajor = orig.ProtoMajor
			protoMinor = orig.ProtoMinor
		}
		if req == nil {
			req = orig.Request
		}
	}
	cp := append([]byte(nil), body...)
	return &http.Response{
		Status:        fmt.Sprintf("%d %s", status, http.StatusText(status)),
		StatusCode:    status,
		Proto:         proto,
		ProtoMajor:    protoMajor,
		ProtoMinor:    protoMinor,
		Header:        clonedHeader,
		Body:          io.NopCloser(bytes.NewReader(cp)),
		ContentLength: int64(len(cp)),
		Request:       req,
	}
}

type bufferedReadCloser struct {
	r      io.Reader
	closer io.Closer
}

func (b *bufferedReadCloser) Read(p []byte) (int, error) {
	return b.r.Read(p)
}

func (b *bufferedReadCloser) Close() error {
	return b.closer.Close()
}

func isSSEResponse(req *http.Request, resp *http.Response) bool {
	if resp == nil || resp.Body == nil || resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return false
	}
	if strings.Contains(strings.ToLower(resp.Header.Get("Content-Type")), "text/event-stream") {
		return true
	}
	if req != nil && req.URL != nil && strings.Contains(req.URL.Path, ":streamGenerateContent") {
		return true
	}
	return false
}

// peekInitialSSEError inspects up to the first SSE data event on a 200 streaming response
// before headers are flushed to the downstream client. If Google emits an immediate in-band
// error frame (e.g. 503 UNAVAILABLE or 429 RESOURCE_EXHAUSTED), the router can still fail over
// horizontally to the same-tier neighbor or return the true HTTP status code cleanly.
func peekInitialSSEError(body io.ReadCloser, idleTimeout time.Duration) (io.ReadCloser, InBandStreamError, bool, bool, error) {
	touch, stop, timedOut := watchIdleStream(idleTimeout, body)
	defer stop()

	br := bufio.NewReaderSize(body, 32*1024)
	var buffered bytes.Buffer

	for lines := 0; lines < maxInitialSSEPeekLines && buffered.Len() < maxInitialSSEPeekBytes; lines++ {
		line, err := br.ReadBytes('\n')
		if len(line) > 0 {
			touch()
			buffered.Write(line)
			trimmed := bytes.TrimSpace(line)
			if bytes.HasPrefix(trimmed, []byte("data:")) {
				payload := bytes.TrimSpace(trimmed[len("data:"):])
				if len(payload) > 0 && !bytes.Equal(payload, []byte("[DONE]")) {
					if ib, ok := DetectInBandSSEError(payload); ok {
						_ = body.Close()
						return nil, ib, true, false, nil
					}
					break
				}
			}
		}
		if err != nil {
			if errors.Is(err, io.EOF) {
				break
			}
			_ = body.Close()
			if timedOut() {
				return nil, InBandStreamError{}, false, true, err
			}
			return nil, InBandStreamError{}, false, false, err
		}
	}

	reconstructed := &bufferedReadCloser{
		r:      io.MultiReader(bytes.NewReader(buffered.Bytes()), br),
		closer: body,
	}
	return reconstructed, InBandStreamError{}, false, false, nil
}

// canSoftBypassBreaker reports whether targetModel may bypass a transient (503) open breaker
// in round 0 because every model in tierModels is currently blocked or unavailable, while fresh
// keys still exist for targetModel. Hard-open breakers (404 model not found) are never bypassed.
func (h *Handler) canSoftBypassBreaker(
	targetModel string,
	tierModels []string,
	round int,
	mb *pool.ModelBreaker,
	triedByModel map[string]map[int]bool,
) bool {
	if round > 0 || mb == nil {
		return false
	}
	if mb.IsHardOpen(targetModel) {
		return false
	}
	for _, m := range tierModels {
		if mb.CanAllow(m) && h.Pool.HasEligibleSlotForModel(m, triedByModel[m], defaultTransientSlotWait) {
			return false
		}
	}
	return h.Pool.HasEligibleSlotForModel(targetModel, triedByModel[targetModel], 0)
}

func (h *Handler) peekNextTierTarget(
	tierModels []string,
	curRound, curIdx, maxRounds int,
	mb *pool.ModelBreaker,
	triedByModel map[string]map[int]bool,
	nextRoundBackoff time.Duration,
) (nextModel string, nextRound int, ok bool) {
	for r := curRound; r < maxRounds; r++ {
		startIdx := 0
		maxWait := defaultTransientSlotWait
		if r == curRound && curIdx >= 0 {
			startIdx = curIdx + 1
		} else if nextRoundBackoff > 0 {
			maxWait += nextRoundBackoff
		}
		for i := startIdx; i < len(tierModels); i++ {
			candidate := tierModels[i]
			if !mb.CanAllow(candidate) && !h.canSoftBypassBreaker(candidate, tierModels, r, mb, triedByModel) {
				continue
			}
			if h.Pool.HasEligibleSlotForModel(candidate, triedByModel[candidate], maxWait) {
				return candidate, r, true
			}
		}
	}
	return "", 0, false
}

func (h *Handler) hasReadyTierNeighbor(
	tierModels []string,
	curIdx int,
	mb *pool.ModelBreaker,
	triedByModel map[string]map[int]bool,
) bool {
	for i := curIdx + 1; i < len(tierModels); i++ {
		m := tierModels[i]
		if mb.CanAllow(m) && h.Pool.HasEligibleSlotForModel(m, triedByModel[m], 0) {
			return true
		}
	}
	return false
}

func nextTierModelInRound(tierModels []string, curIdx int) string {
	if curIdx+1 < len(tierModels) {
		return tierModels[curIdx+1]
	}
	return ""
}

func (h *Handler) logRetryDecision(
	tierName string,
	activeModel string,
	reason string,
	slotIndex int,
	tierModels []string,
	curRound, curIdx, maxRounds int,
	mb *pool.ModelBreaker,
	triedByModel map[string]map[int]bool,
	nextRoundBackoff time.Duration,
) bool {
	nextModel, nextRound, hasNext := h.peekNextTierTarget(tierModels, curRound, curIdx, maxRounds, mb, triedByModel, nextRoundBackoff)
	if !hasNext {
		return false
	}
	if nextModel != activeModel {
		log.Printf("[FALLBACK] tier=%s model=%s failed (%s, key=#%d) -> retrying neighbor %s (round %d/%d)",
			tierName, activeModel, reason, slotIndex, nextModel, nextRound+1, maxRounds)
	} else {
		log.Printf("[FALLBACK] tier=%s model=%s failed (%s, key=#%d) -> retrying %s on next key (round %d/%d)",
			tierName, activeModel, reason, slotIndex, nextModel, nextRound+1, maxRounds)
	}
	return true
}

func (h *Handler) returnTierExhausted(
	tierName string,
	tierModels []string,
	lastFail attemptFailure,
	sawBreakerOpen bool,
	sawPermanentExhausted bool,
) (*http.Response, *pool.Slot, func(), error) {
	if lastFail.hasFailure {
		status := lastFail.status
		if status == 0 {
			status = http.StatusServiceUnavailable
		}
		log.Printf("[FALLBACK] tier=%s model=%s failed (%s, key=#%d) -> tier exhausted, returning error (status=%d, models=%v)",
			tierName, lastFail.model, lastFail.reason, lastFail.slotIndex, status, tierModels)
		if lastFail.resp != nil {
			return lastFail.resp, lastFail.slot, func() {}, nil
		}
		return nil, nil, nil, &TierExhaustedError{
			Tier:   tierName,
			Models: append([]string(nil), tierModels...),
			Status: status,
			Msg:    fmt.Sprintf("tier %s exhausted (%s on %s): %s", tierName, lastFail.reason, lastFail.model, strings.Join(tierModels, ", ")),
			Cause:  lastFail.err,
		}
	}

	if sawBreakerOpen && !sawPermanentExhausted {
		log.Printf("[FALLBACK] tier=%s models=%v unavailable (circuit breaker open) -> tier exhausted, returning error (status=%d)",
			tierName, tierModels, http.StatusServiceUnavailable)
		return nil, nil, nil, &TierExhaustedError{
			Tier:   tierName,
			Models: append([]string(nil), tierModels...),
			Status: http.StatusServiceUnavailable,
			Msg:    fmt.Sprintf("all models in tier %s are temporarily unavailable (circuit breaker open): %s", tierName, strings.Join(tierModels, ", ")),
		}
	}

	log.Printf("[FALLBACK] tier=%s models=%v unavailable (all keys cooling/exhausted) -> tier exhausted, returning error (status=%d)",
		tierName, tierModels, http.StatusTooManyRequests)
	if sawPermanentExhausted {
		return nil, nil, nil, fmt.Errorf("%w: %w", pool.ErrAllKeysExhausted, pool.ErrPermanentPoolExhausted)
	}
	return nil, nil, nil, pool.ErrAllKeysExhausted
}

type attemptOutcome int

const (
	outcomeReturn attemptOutcome = iota
	outcomeNextModel
	outcomeRetrySameModel
)

func (h *Handler) doWithRetry(ctx context.Context, modelName string, buildReq func(slot *pool.Slot) (*http.Request, error)) (*http.Response, *pool.Slot, func(), error) {
	modelName = CanonicalizeModel(modelName)
	tierModels := FallbackChain(modelName)
	tierName := TierName(modelName)

	maxRounds := defaultMaxTierRounds
	if len(tierModels) == 1 {
		maxRounds = defaultSingleModelRounds
	}

	triedByModel := make(map[string]map[int]bool, len(tierModels))
	for _, m := range tierModels {
		triedByModel[m] = make(map[int]bool)
	}

	var (
		cachedBaseBody  []byte
		cachedEffort    string
		cachedBodyRead  bool
		cachedRewritten map[string][]byte
	)

	mb := h.Pool.ModelBreaker()
	attemptNum := 0
	deadKeyRetries := 0
	retryDeadline := time.Now().Add(defaultRetryBudget)

	var (
		lastFail              attemptFailure
		sawBreakerOpen        bool
		sawPermanentExhausted bool
		prevRoundBackoffCode  int
		prevRoundBackoffMsg   string
	)

	exhaustedEarly := false

	for round := 0; round < maxRounds && !exhaustedEarly; round++ {
		if round > 0 && prevRoundBackoffCode != 0 {
			if err := ctx.Err(); err != nil {
				return nil, nil, nil, err
			}
			if attemptNum > 0 && time.Now().After(retryDeadline) {
				break
			}
			if backoffDur := h.retryBackoffDuration(round, prevRoundBackoffCode); backoffDur > 0 {
				nextModel, _, hasNext := h.peekNextTierTarget(tierModels, round, -1, maxRounds, mb, triedByModel, backoffDur)
				if !hasNext {
					break
				}
				log.Printf("[BACKOFF] tier=%s round=%d/%d waiting %s before retrying %s after %s",
					tierName, round+1, maxRounds, backoffDur.Round(time.Millisecond), nextModel, prevRoundBackoffMsg)
				timer := time.NewTimer(backoffDur)
				select {
				case <-ctx.Done():
					timer.Stop()
					return nil, nil, nil, ctx.Err()
				case <-timer.C:
				}
			}
		}

		roundHadAttempt := false
		roundBackoffCode := 0
		roundBackoffMsg := ""

		recordRoundBackoff := func(status int, reason string) {
			if status == http.StatusServiceUnavailable || status == http.StatusLocked {
				roundBackoffCode = status
				roundBackoffMsg = reason
				return
			}
			if status == http.StatusTooManyRequests &&
				roundBackoffCode != http.StatusServiceUnavailable &&
				roundBackoffCode != http.StatusLocked {
				roundBackoffCode = status
				roundBackoffMsg = reason
			}
		}

		for idx := 0; idx < len(tierModels) && !exhaustedEarly; idx++ {
			targetModel := tierModels[idx]

			// Inner loop repeats ONLY when an API key is permanently invalid (403/API_KEY_INVALID),
			// keeping the request on the same model while rotating away from dead keys.
			for {
				resResp, resSlot, resCleanup, resErr, outcome := func() (*http.Response, *pool.Slot, func(), error, attemptOutcome) {
					if err := ctx.Err(); err != nil {
						return nil, nil, nil, err, outcomeReturn
					}
					if attemptNum > 0 && time.Now().After(retryDeadline) {
						exhaustedEarly = true
						return nil, nil, nil, nil, outcomeNextModel
					}

					allowed, releaseProbe := mb.AllowProbe(targetModel)
					defer releaseProbe()
					if !allowed {
						if h.canSoftBypassBreaker(targetModel, tierModels, round, mb, triedByModel) {
							log.Printf("[BREAKER] tier=%s all models open -> probing %s on fresh key", tierName, targetModel)
						} else {
							sawBreakerOpen = true
							if next := nextTierModelInRound(tierModels, idx); next != "" {
								log.Printf("[BREAKER] tier=%s model=%s breaker open -> skipping to tier neighbor %s", tierName, targetModel, next)
							} else {
								log.Printf("[BREAKER] tier=%s model=%s breaker open", tierName, targetModel)
							}
							return nil, nil, nil, nil, outcomeNextModel
						}
					}

					slotWait := defaultTransientSlotWait
					if len(tierModels) > 1 && h.hasReadyTierNeighbor(tierModels, idx, mb, triedByModel) {
						slotWait = 0
					}

					slot, err := h.Pool.AcquireSlotForModelWithWait(ctx, targetModel, triedByModel[targetModel], slotWait)
					if err != nil {
						if errors.Is(err, context.Canceled) || errors.Is(err, context.DeadlineExceeded) ||
							errors.Is(err, pool.ErrNoKeysAvailable) {
							return nil, nil, nil, err, outcomeReturn
						}
						if errors.Is(err, pool.ErrPermanentPoolExhausted) {
							sawPermanentExhausted = true
						}
						if next := nextTierModelInRound(tierModels, idx); next != "" {
							log.Printf("[FALLBACK] tier=%s model=%s unavailable (%v) -> trying tier neighbor %s", tierName, targetModel, err, next)
						}
						return nil, nil, nil, nil, outcomeNextModel
					}

					roundHadAttempt = true
					attemptNum++

					req, err := buildReq(slot)
					if err != nil {
						return nil, nil, nil, err, outcomeReturn
					}

					activeModel := targetModel
					if req.URL != nil {
						if m := parseModelFromPath(req.URL.Path); m != "" {
							newPath := setModelInPath(req.URL.Path, targetModel)
							if newPath != req.URL.Path {
								u := *req.URL
								u.Path = newPath
								u.RawPath = ""
								req.URL = &u
							}
						}
					}

					log.Printf("[ROUTE] Request -> Key #%d (%s, tier=%s)", slot.Index, activeModel, tierName)

					// Re-apply thinkingConfig for the active model when an effort header is set,
					// and always strip thinkingConfig for gemma-* models, caching rewritten payloads per
					// activeModel so retries do not re-marshal large bodies.
					// Strip internal router headers before sending upstream to Google.
					effort := ResolveEffortFromHeader(req.Header)
					if (effort != "" || IsGemmaModel(activeModel) || cachedBodyRead) && req.Body != nil {
						if !cachedBodyRead {
							if bodyBytes, readErr := io.ReadAll(req.Body); readErr == nil {
								_ = req.Body.Close()
								cachedBaseBody = bodyBytes
								cachedEffort = effort
								cachedRewritten = make(map[string][]byte)
								cachedBodyRead = true
							}
						}
						if cachedBodyRead {
							rewritten, ok := cachedRewritten[activeModel]
							if !ok {
								if IsGemmaModel(activeModel) {
									rewritten = StripThinkingConfig(cachedBaseBody)
								} else if cachedEffort != "" {
									rewritten = ApplyReasoningToGeminiBody(cachedBaseBody, activeModel, cachedEffort, activeModel != modelName)
								} else {
									rewritten = cachedBaseBody
								}
								cachedRewritten[activeModel] = rewritten
							}
							req.Body = io.NopCloser(bytes.NewReader(rewritten))
							req.ContentLength = int64(len(rewritten))
						}
					}
					req.Header.Del("X-Reasoning-Effort")
					req.Header.Del("X-Thinking-Level")

					var (
						attemptCtx    context.Context
						cancelAttempt context.CancelFunc
						headerTimer   *time.Timer
						// headerState: 0 = awaiting headers, 1 = headers received, 2 = header timeout fired
						headerState atomic.Int32
					)
					if hdrTimeout := h.headerTimeoutForAttempt(req, activeModel, attemptNum); hdrTimeout > 0 {
						attemptCtx, cancelAttempt = context.WithCancel(ctx)
						req = req.WithContext(attemptCtx)
						headerTimer = time.AfterFunc(hdrTimeout, func() {
							if headerState.CompareAndSwap(0, 2) {
								cancelAttempt()
							}
						})
					} else if req.Context() == context.Background() && ctx != nil && ctx != context.Background() {
						req = req.WithContext(ctx)
					}

					attemptStart := time.Now()
					resp, err := slot.Client.Do(req)
					headersWon := headerState.CompareAndSwap(0, 1)
					if headerTimer != nil {
						headerTimer.Stop()
					}
					attemptElapsed := time.Since(attemptStart)

					// Handle the rare race where headers arrived right after headerTimer fired and canceled attemptCtx.
					if err == nil && !headersWon && headerState.Load() == 2 {
						if resp != nil && resp.Body != nil {
							_ = resp.Body.Close()
						}
						err = context.DeadlineExceeded
					}

					if err != nil {
						if cancelAttempt != nil {
							cancelAttempt()
						}
						// Client canceled or caller deadline elapsed: NEVER penalize the slot, proxy, or model.
						if ctx.Err() != nil {
							if errors.Is(ctx.Err(), context.Canceled) {
								log.Printf("[CANCEL] Key #%d (%s, tier=%s) client canceled after %s awaiting upstream headers (no cooldown)",
									slot.Index, activeModel, tierName, attemptElapsed.Round(100*time.Millisecond))
							}
							return nil, nil, nil, ctx.Err(), outcomeReturn
						}

						triedByModel[activeModel][slot.Index] = true

						if headerState.Load() == 2 || (isTimeoutError(err) && !isDialOrProxyError(err)) {
							timeoutErr := fmt.Errorf("upstream timeout after %s", attemptElapsed.Round(100*time.Millisecond))
							h.Pool.MarkHeaderTimeoutForModel(slot, activeModel, timeoutErr)
							lastFail = attemptFailure{
								hasFailure: true,
								slot:       slot,
								slotIndex:  slot.Index,
								status:     http.StatusGatewayTimeout,
								err:        timeoutErr,
								model:      activeModel,
								reason:     timeoutErr.Error(),
							}
							nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
							if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
								exhaustedEarly = true
							}
							return nil, nil, nil, nil, outcomeNextModel
						}

						if isDialOrProxyError(err) {
							h.Pool.MarkProxyError(slot, err)
						} else {
							h.Pool.MarkNetworkError(slot, err)
						}
						failStatus := http.StatusBadGateway
						if isTimeoutError(err) {
							failStatus = http.StatusGatewayTimeout
						}
						lastFail = attemptFailure{
							hasFailure: true,
							slot:       slot,
							slotIndex:  slot.Index,
							status:     failStatus,
							err:        err,
							model:      activeModel,
							reason:     fmt.Sprintf("network error: %v", err),
						}
						nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
						if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
							exhaustedEarly = true
						}
						return nil, nil, nil, nil, outcomeNextModel
					}

					cleanupAttempt := func() {
						if cancelAttempt != nil {
							cancelAttempt()
						}
					}

					status := resp.StatusCode

					if status == http.StatusTooManyRequests { // 429
						errBody, _ := io.ReadAll(io.LimitReader(resp.Body, 64*1024))
						respHeader := resp.Header.Clone()
						retryAfter := strings.TrimSpace(respHeader.Get("Retry-After"))
						resp.Body.Close()
						cdInfo := h.Pool.Handle429ForModel(slot, activeModel, respHeader, errBody)
						cleanupAttempt()

						snippet := strings.Join(strings.Fields(string(errBody)), " ")
						if len(snippet) > 200 {
							snippet = snippet[:200] + "..."
						}
						pauseKind := "rpm_cooldown"
						if cdInfo.Daily {
							pauseKind = "daily_quota_ban"
						}
						pauseUntil := cdInfo.Until.UTC().Format(time.RFC3339)
						pauseDur := time.Until(cdInfo.Until).Round(time.Second)
						if pauseDur < 0 {
							pauseDur = 0
						}
						log.Printf("[RETRY] Key #%d (%s) model=%s HTTP %d | Retry-After: %q | Pause: %s (%s, until %s) | Body: %s",
							slot.Index, pool.MaskKey(slot.Key), activeModel, status, retryAfter, pauseKind, pauseDur, pauseUntil, snippet)

						triedByModel[activeModel][slot.Index] = true
						lastFail = attemptFailure{
							hasFailure:   true,
							resp:         buildBufferedErrorResponse(resp, req, status, respHeader, errBody),
							slot:         slot,
							slotIndex:    slot.Index,
							status:       status,
							model:        activeModel,
							reason:       fmt.Sprintf("HTTP %d", status),
							needsBackoff: true,
						}
						recordRoundBackoff(status, lastFail.reason)
						nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
						if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
							exhaustedEarly = true
						}
						return nil, nil, nil, nil, outcomeNextModel
					}

					if status == http.StatusServiceUnavailable || status == http.StatusLocked { // 503, 423
						errBody, _ := io.ReadAll(io.LimitReader(resp.Body, 32*1024))
						respHeader := resp.Header.Clone()
						resp.Body.Close()
						h.Pool.MarkShortCooldownForModel(slot, activeModel, status, string(errBody))
						if pool.IsModelUnavailableStatus(status) {
							mb.RecordModelFailure(activeModel, slot.Index, false)
						}
						cleanupAttempt()

						triedByModel[activeModel][slot.Index] = true
						lastFail = attemptFailure{
							hasFailure:   true,
							resp:         buildBufferedErrorResponse(resp, req, status, respHeader, errBody),
							slot:         slot,
							slotIndex:    slot.Index,
							status:       status,
							model:        activeModel,
							reason:       fmt.Sprintf("HTTP %d", status),
							needsBackoff: true,
						}
						recordRoundBackoff(status, lastFail.reason)
						nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
						if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
							exhaustedEarly = true
						}
						return nil, nil, nil, nil, outcomeNextModel
					}

					if status == http.StatusInternalServerError || status == http.StatusBadGateway ||
						status == http.StatusGatewayTimeout { // 500, 502, 504
						errBody, _ := io.ReadAll(io.LimitReader(resp.Body, 32*1024))
						respHeader := resp.Header.Clone()
						resp.Body.Close()
						cleanupAttempt()

						h.Pool.MarkTransientCooldown(slot, 200*time.Millisecond)
						triedByModel[activeModel][slot.Index] = true
						lastFail = attemptFailure{
							hasFailure: true,
							resp:       buildBufferedErrorResponse(resp, req, status, respHeader, errBody),
							slot:       slot,
							slotIndex:  slot.Index,
							status:     status,
							model:      activeModel,
							reason:     fmt.Sprintf("HTTP %d", status),
						}
						nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
						if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
							exhaustedEarly = true
						}
						return nil, nil, nil, nil, outcomeNextModel
					}

					if status == http.StatusNotFound { // 404
						errBody, _ := io.ReadAll(io.LimitReader(resp.Body, 64*1024))
						respHeader := resp.Header.Clone()
						resp.Body.Close()
						mb.RecordModelFailure(activeModel, slot.Index, pool.ShouldTripImmediate(status, errBody))
						cleanupAttempt()

						triedByModel[activeModel][slot.Index] = true
						lastFail = attemptFailure{
							hasFailure: true,
							resp:       buildBufferedErrorResponse(resp, req, status, respHeader, errBody),
							slot:       slot,
							slotIndex:  slot.Index,
							status:     status,
							model:      activeModel,
							reason:     "HTTP 404",
						}
						nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
						if len(tierModels) > 1 && h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
							return nil, nil, nil, nil, outcomeNextModel
						}
						exhaustedEarly = true
						return nil, nil, nil, nil, outcomeNextModel
					}

					if status == http.StatusForbidden || status == http.StatusBadRequest { // 403, 400
						errBody, _ := io.ReadAll(io.LimitReader(resp.Body, 256*1024))
						respHeader := resp.Header.Clone()
						resp.Body.Close()
						if isInvalidKeyError(status, errBody) {
							log.Printf("[RETRY] Key #%d HTTP %d invalid key, marking dead and switching key for %s...", slot.Index, status, activeModel)
							h.Pool.MarkDead(slot, fmt.Sprintf("HTTP %d: invalid or disabled API key", status))
							cleanupAttempt()
							triedByModel[activeModel][slot.Index] = true
							lastFail = attemptFailure{
								hasFailure: true,
								resp:       buildBufferedErrorResponse(resp, req, status, respHeader, errBody),
								slot:       slot,
								slotIndex:  slot.Index,
								status:     status,
								model:      activeModel,
								reason:     fmt.Sprintf("HTTP %d invalid key", status),
							}
							deadKeyRetries++
							if deadKeyRetries < maxDeadKeyRetries {
								return nil, nil, nil, nil, outcomeRetrySameModel // stay on same model, rotate key
							}
							exhaustedEarly = true
							return nil, nil, nil, nil, outcomeNextModel
						}
						// Malformed user prompt or unrecoverable client error; return response as-is.
						resp.Body = io.NopCloser(bytes.NewReader(errBody))
						return resp, slot, cleanupAttempt, nil, outcomeReturn
					}

					// For streaming 2xx SSE responses, peek up to the first SSE data frame before
					// committing HTTP 200 to the client so immediate in-band 503/429/5xx errors
					// trigger horizontal tier fallback identically to non-streaming requests.
					if isSSEResponse(req, resp) {
						reconstructed, ibErr, hasInBandErr, peekTimedOut, peekErr := peekInitialSSEError(resp.Body, h.streamIdleTimeout())
						if hasInBandErr {
							cleanupAttempt()
							code := ibErr.Code
							if code == 0 {
								code = http.StatusBadGateway
							}
							triedByModel[activeModel][slot.Index] = true
							if code == http.StatusForbidden || isInvalidKeyError(code, ibErr.Raw) {
								log.Printf("[RETRY] Key #%d in-band SSE %d invalid key, marking dead and switching key for %s...", slot.Index, code, activeModel)
								h.Pool.MarkDead(slot, fmt.Sprintf("in-band SSE %d: %s", code, ibErr.Message))
								lastFail = attemptFailure{
									hasFailure: true,
									resp:       buildBufferedErrorResponse(resp, req, code, nil, ibErr.Raw),
									slot:       slot,
									slotIndex:  slot.Index,
									status:     code,
									model:      activeModel,
									reason:     fmt.Sprintf("in-band SSE %d invalid key", code),
								}
								deadKeyRetries++
								if deadKeyRetries < maxDeadKeyRetries {
									return nil, nil, nil, nil, outcomeRetrySameModel
								}
								exhaustedEarly = true
								return nil, nil, nil, nil, outcomeNextModel
							}
							retryableInBand := false
							needsBackoff := false
							switch code {
							case http.StatusTooManyRequests:
								h.Pool.Handle429ForModel(slot, activeModel, nil, ibErr.Raw)
								retryableInBand = true
								needsBackoff = true
							case http.StatusServiceUnavailable, http.StatusLocked:
								h.Pool.MarkShortCooldownForModel(slot, activeModel, code, ibErr.Message)
								mb.RecordModelFailure(activeModel, slot.Index, false)
								retryableInBand = true
								needsBackoff = true
							case http.StatusInternalServerError, http.StatusBadGateway, http.StatusGatewayTimeout:
								h.Pool.MarkTransientCooldown(slot, 200*time.Millisecond)
								retryableInBand = true
							case http.StatusNotFound:
								mb.RecordModelFailure(activeModel, slot.Index, true)
								retryableInBand = len(tierModels) > 1
							}
							errResp := buildBufferedErrorResponse(resp, req, code, nil, ibErr.Raw)
							if !retryableInBand {
								return errResp, slot, func() {}, nil, outcomeReturn
							}
							lastFail = attemptFailure{
								hasFailure:   true,
								resp:         errResp,
								slot:         slot,
								slotIndex:    slot.Index,
								status:       code,
								model:        activeModel,
								reason:       fmt.Sprintf("in-band SSE %d", code),
								needsBackoff: needsBackoff,
							}
							if needsBackoff {
								recordRoundBackoff(code, lastFail.reason)
							}
							nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
							if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
								exhaustedEarly = true
							}
							return nil, nil, nil, nil, outcomeNextModel
						}
						if peekTimedOut || peekErr != nil {
							cleanupAttempt()
							if ctx.Err() != nil {
								return nil, nil, nil, ctx.Err(), outcomeReturn
							}
							triedByModel[activeModel][slot.Index] = true
							if peekTimedOut {
								timeoutErr := fmt.Errorf("stream idle timeout before first chunk after %s", h.streamIdleTimeout())
								h.Pool.MarkHeaderTimeoutForModel(slot, activeModel, timeoutErr)
								lastFail = attemptFailure{
									hasFailure: true,
									slot:       slot,
									slotIndex:  slot.Index,
									status:     http.StatusGatewayTimeout,
									err:        timeoutErr,
									model:      activeModel,
									reason:     timeoutErr.Error(),
								}
							} else {
								h.Pool.MarkNetworkError(slot, peekErr)
								lastFail = attemptFailure{
									hasFailure: true,
									slot:       slot,
									slotIndex:  slot.Index,
									status:     http.StatusBadGateway,
									err:        peekErr,
									model:      activeModel,
									reason:     fmt.Sprintf("stream read error: %v", peekErr),
								}
							}
							nextBackoff := h.baseBackoffDuration(round+1, roundBackoffCode)
							if !h.logRetryDecision(tierName, activeModel, lastFail.reason, slot.Index, tierModels, round, idx, maxRounds, mb, triedByModel, nextBackoff) {
								exhaustedEarly = true
							}
							return nil, nil, nil, nil, outcomeNextModel
						}
						resp.Body = reconstructed
					}

					// Successful response (200 OK or other 2xx)
					if status >= 200 && status < 300 {
						h.Pool.MarkSuccessForModel(slot, activeModel)
						mb.RecordSuccess(activeModel)
					}
					return resp, slot, cleanupAttempt, nil, outcomeReturn
				}()

				if outcome == outcomeReturn {
					return resResp, resSlot, resCleanup, resErr
				}
				if outcome == outcomeRetrySameModel {
					continue
				}
				break
			}
		}

		prevRoundBackoffCode = roundBackoffCode
		prevRoundBackoffMsg = roundBackoffMsg

		if !roundHadAttempt {
			break
		}
	}

	return h.returnTierExhausted(tierName, tierModels, lastFail, sawBreakerOpen, sawPermanentExhausted)
}

func isInvalidKeyError(statusCode int, body []byte) bool {
	if statusCode == http.StatusForbidden {
		return true
	}
	s := string(body)
	return strings.Contains(s, "API_KEY_INVALID") ||
		strings.Contains(s, "API key not valid") ||
		strings.Contains(s, "API key expired")
}

func writeJSONError(w http.ResponseWriter, status int, msg string) {
	grpcStatus := "INTERNAL"
	switch status {
	case http.StatusBadRequest:
		grpcStatus = "INVALID_ARGUMENT"
	case http.StatusForbidden:
		grpcStatus = "PERMISSION_DENIED"
	case http.StatusNotFound:
		grpcStatus = "NOT_FOUND"
	case http.StatusTooManyRequests:
		grpcStatus = "RESOURCE_EXHAUSTED"
	case http.StatusServiceUnavailable:
		grpcStatus = "UNAVAILABLE"
	case http.StatusGatewayTimeout:
		grpcStatus = "DEADLINE_EXCEEDED"
	}
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(map[string]any{
		"error": map[string]any{
			"message": msg,
			"type":    "router_error",
			"status":  grpcStatus,
			"code":    status,
		},
	})
}

func writePoolExhaustedError(w http.ResponseWriter, err error) {
	if errors.Is(err, pool.ErrNoKeysAvailable) {
		writeJSONError(w, http.StatusServiceUnavailable, "no Gemini API keys configured in keys.txt")
		return
	}
	var tierErr *TierExhaustedError
	if errors.As(err, &tierErr) {
		status := tierErr.Status
		if status == 0 {
			status = http.StatusServiceUnavailable
		}
		writeJSONError(w, status, tierErr.Error())
		return
	}
	if errors.Is(err, pool.ErrAllKeysExhausted) {
		writeJSONError(w, http.StatusTooManyRequests, "all Gemini API keys are currently in cooldown or dead")
		return
	}
	if errors.Is(err, context.Canceled) {
		return
	}
	if errors.Is(err, context.DeadlineExceeded) {
		writeJSONError(w, http.StatusGatewayTimeout, err.Error())
		return
	}
	writeJSONError(w, http.StatusBadGateway, err.Error())
}
