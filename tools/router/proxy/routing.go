package proxy

import (
	"encoding/json"
	"net/http"
	"strings"
	"sync"
)

const (
	ModelHelium      = "gemini-helium"
	ModelHydrogen    = "gemini-4-hydrogen"
	ModelFlash38     = "gemini-3.8-flash"
	ModelFlash36     = "gemini-3.6-flash"
	ModelFlash3      = "gemini-3-flash-preview"
	ModelFlashLite35 = "gemini-3.5-flash-lite"
	ModelFlashLite31 = "gemini-3.1-flash-lite"
	ModelGemma4_31B  = "gemma-4-31b-it"
	ModelGemma4_26B  = "gemma-4-26b-a4b-it"
)

// PrimaryModels defines the ordered selectable starting models for the router.
var PrimaryModels = []string{
	ModelHelium,
	ModelHydrogen,
	ModelFlash38,
	ModelFlash36,
	ModelFlash3,
	ModelFlashLite35,
	ModelFlashLite31,
	ModelGemma4_31B,
	ModelGemma4_26B,
}

// SupportedEfforts defines the valid reasoning effort levels.
var SupportedEfforts = []string{"low", "medium", "high"}

// ModelTier defines an isolated horizontal fallback group.
// Models within the same tier may fail over to one another, but the router
// must never downgrade across tiers to weaker models.
type ModelTier struct {
	Name   string
	Models []string
}

// modelTiers defines the strict, isolated horizontal tiers.
var modelTiers = []ModelTier{
	{
		Name:   "top",
		Models: []string{ModelHelium, ModelHydrogen},
	},
	{
		Name:   "mid",
		Models: []string{ModelFlash38, ModelFlash36},
	},
	{
		Name:   "lite",
		Models: []string{ModelFlashLite35, ModelFlashLite31},
	},
	{
		Name:   "gemma",
		Models: []string{ModelGemma4_31B, ModelGemma4_26B},
	},
	{
		Name:   "flash3",
		Models: []string{ModelFlash3},
	},
}

// fallbackChains maps each starting model to its deterministic, cycle-free
// horizontal fallback chain strictly within its own tier.
var fallbackChains = buildTierFallbackChains()

// modelTierNames maps each canonical model ID to its tier name.
var modelTierNames = buildModelTierNames()

func buildTierFallbackChains() map[string][]string {
	chains := make(map[string][]string)
	for _, tier := range modelTiers {
		for i, start := range tier.Models {
			chain := make([]string, 0, len(tier.Models))
			chain = append(chain, start)
			for j := 1; j < len(tier.Models); j++ {
				chain = append(chain, tier.Models[(i+j)%len(tier.Models)])
			}
			chains[start] = chain
		}
	}
	return chains
}

func buildModelTierNames() map[string]string {
	names := make(map[string]string)
	for _, tier := range modelTiers {
		for _, m := range tier.Models {
			names[m] = tier.Name
		}
	}
	return names
}

// TierName returns the isolated tier name for model ("top", "mid", "lite", "gemma", "flash3", or "isolated").
func TierName(model string) string {
	base, _ := ParseModelAndEffort(strings.TrimPrefix(strings.TrimSpace(model), "models/"))
	if name, ok := modelTierNames[base]; ok {
		return name
	}
	return "isolated"
}

// RoutingConfig represents the active default model and reasoning effort configuration.
type RoutingConfig struct {
	DefaultModel     string   `json:"default_model"`
	ReasoningEffort  string   `json:"reasoning_effort"`
	Tier             string   `json:"tier,omitempty"`
	FallbackChain    []string `json:"fallback_chain"`
	AvailableModels  []string `json:"available_models"`
	AvailableEfforts []string `json:"available_efforts"`
}

type routingState struct {
	mu              sync.RWMutex
	defaultModel    string
	reasoningEffort string
}

func defaultRoutingState() routingState {
	return routingState{
		defaultModel:    ModelFlash36,
		reasoningEffort: "medium",
	}
}

// GetRoutingConfig returns a snapshot of the current routing and fallback configuration.
func (h *Handler) GetRoutingConfig() RoutingConfig {
	h.routing.mu.RLock()
	model := h.routing.defaultModel
	effort := h.routing.reasoningEffort
	h.routing.mu.RUnlock()

	if model == "" {
		model = ModelFlash36
	}
	return RoutingConfig{
		DefaultModel:     model,
		ReasoningEffort:  effort,
		Tier:             TierName(model),
		FallbackChain:    FallbackChain(model),
		AvailableModels:  append([]string(nil), PrimaryModels...),
		AvailableEfforts: append([]string(nil), SupportedEfforts...),
	}
}

// SetRoutingConfig updates the active starting model and/or reasoning effort.
// Empty strings keep the existing value for that field unless explicitly cleared via valid input.
func (h *Handler) SetRoutingConfig(defaultModel, reasoningEffort string) RoutingConfig {
	h.routing.mu.Lock()
	if m := strings.TrimSpace(defaultModel); m != "" {
		m = strings.TrimPrefix(m, "models/")
		parsed, parsedEffort := ParseModelAndEffort(m)
		if IsKnownPrimaryModel(parsed) {
			h.routing.defaultModel = parsed
			if parsedEffort != "" && strings.TrimSpace(reasoningEffort) == "" {
				h.routing.reasoningEffort = parsedEffort
			}
		}
	}
	if strings.TrimSpace(reasoningEffort) != "" {
		if norm, ok := NormalizeReasoningEffort(reasoningEffort); ok {
			h.routing.reasoningEffort = norm
		}
	}
	model := h.routing.defaultModel
	effort := h.routing.reasoningEffort
	h.routing.mu.Unlock()

	if model == "" {
		model = ModelFlash36
	}
	return RoutingConfig{
		DefaultModel:     model,
		ReasoningEffort:  effort,
		Tier:             TierName(model),
		FallbackChain:    FallbackChain(model),
		AvailableModels:  append([]string(nil), PrimaryModels...),
		AvailableEfforts: append([]string(nil), SupportedEfforts...),
	}
}

// IsKnownPrimaryModel reports whether model is one of the primary configured families.
func IsKnownPrimaryModel(model string) bool {
	_, ok := fallbackChains[model]
	return ok
}

// IsGemmaModel reports whether model belongs to the gemma-* model family.
func IsGemmaModel(model string) bool {
	s := strings.TrimPrefix(strings.TrimSpace(model), "models/")
	base, _ := ParseModelAndEffort(s)
	return strings.HasPrefix(strings.ToLower(base), "gemma-")
}

// StripThinkingConfig removes generationConfig.thinkingConfig from a Gemini request body
// if present, deleting generationConfig itself if it becomes empty.
func StripThinkingConfig(body []byte) []byte {
	if len(body) == 0 {
		return body
	}
	var payload map[string]any
	if err := json.Unmarshal(body, &payload); err != nil {
		return body
	}
	genCfg, ok := payload["generationConfig"].(map[string]any)
	if !ok || genCfg == nil {
		return body
	}
	if _, hasThinking := genCfg["thinkingConfig"]; !hasThinking {
		return body
	}
	delete(genCfg, "thinkingConfig")
	if len(genCfg) == 0 {
		delete(payload, "generationConfig")
	}
	out, err := json.Marshal(payload)
	if err != nil {
		return body
	}
	return out
}

// FallbackChain returns the ordered, cycle-free horizontal fallback chain
// strictly within startModel's isolated tier (no downgrading to weaker tiers):
// - Top tier:   gemini-helium <-> gemini-4-hydrogen (alias: gemini-hydrogen)
// - Mid tier:   gemini-3.8-flash <-> gemini-3.6-flash
// - Lite tier:  gemini-3.5-flash-lite <-> gemini-3.1-flash-lite
// - Gemma tier: gemma-4-31b-it (alias: gemma-4-31b) <-> gemma-4-26b-a4b-it (alias: gemma-4-26b)
// - Flash3:     gemini-3-flash-preview (alias: gemini-3-flash) [isolated]
// Any other model returns a single-element slice containing itself.
func FallbackChain(startModel string) []string {
	startModel = strings.TrimPrefix(strings.TrimSpace(startModel), "models/")
	base, _ := ParseModelAndEffort(startModel)
	if chain, ok := fallbackChains[base]; ok {
		cp := make([]string, len(chain))
		copy(cp, chain)
		return cp
	}
	if base == "" {
		return []string{ModelFlash36}
	}
	return []string{base}
}

// ModelAtFallbackStep returns the model at step index in startModel's fallback chain,
// clamping to the last model so it never loops or panics.
func ModelAtFallbackStep(startModel string, step int) string {
	chain := FallbackChain(startModel)
	if step <= 0 {
		return chain[0]
	}
	if step >= len(chain) {
		return chain[len(chain)-1]
	}
	return chain[step]
}

// NormalizeReasoningEffort normalizes effort values to "low", "medium", or "high".
func NormalizeReasoningEffort(raw string) (string, bool) {
	switch strings.ToLower(strings.TrimSpace(raw)) {
	case "low", "minimal":
		return "low", true
	case "medium", "med", "default", "balanced":
		return "medium", true
	case "high", "max", "deep":
		return "high", true
	default:
		return "", false
	}
}

// modelAliases maps friendly/shorthand model IDs to their canonical upstream Gemini model IDs.
var modelAliases = map[string]string{
	"gemini-hydrogen": ModelHydrogen,
	"gemini-3-flash":  ModelFlash3,
	"gemma-4-31b":     ModelGemma4_31B,
	"gemma-4-26b":     ModelGemma4_26B,
}

// CanonicalizeModel normalizes shorthand model aliases (such as "gemini-hydrogen" -> "gemini-4-hydrogen")
// while stripping any leading "models/" prefix.
func CanonicalizeModel(raw string) string {
	s := strings.TrimPrefix(strings.TrimSpace(raw), "models/")
	if canon, ok := modelAliases[strings.ToLower(s)]; ok {
		return canon
	}
	return s
}

// ParseModelAndEffort splits an optional "-low"/"-medium"/"-high" or ":low"/":medium"/":high"
// suffix from a model ID and canonicalizes known aliases.
// For example, "gemini-helium-high" -> ("gemini-helium", "high"),
// "gemini-hydrogen" -> ("gemini-4-hydrogen", ""),
// "gemini-hydrogen-high" -> ("gemini-4-hydrogen", "high").
func ParseModelAndEffort(raw string) (string, string) {
	s := strings.TrimPrefix(strings.TrimSpace(raw), "models/")
	if s == "" {
		return "", ""
	}
	if canon, ok := modelAliases[strings.ToLower(s)]; ok {
		return canon, ""
	}
	for _, sep := range []string{":", "-"} {
		idx := strings.LastIndex(s, sep)
		if idx <= 0 {
			continue
		}
		candidateModel := CanonicalizeModel(s[:idx])
		candidateEffort := s[idx+1:]
		if norm, ok := NormalizeReasoningEffort(candidateEffort); ok {
			if _, known := fallbackChains[candidateModel]; known {
				return candidateModel, norm
			}
			switch candidateModel {
			case "gemini-4-helium", "gemini-3-flash-preview":
				return candidateModel, norm
			}
		}
	}
	return CanonicalizeModel(s), ""
}

// ResolveEffortFromHeader reads an explicit reasoning effort from request headers.
func ResolveEffortFromHeader(h http.Header) string {
	if h == nil {
		return ""
	}
	for _, key := range []string{"X-Reasoning-Effort", "X-Thinking-Level"} {
		if norm, ok := NormalizeReasoningEffort(h.Get(key)); ok {
			return norm
		}
	}
	return ""
}

// MapReasoningForModel returns the effective reasoning effort supported by model
// and the upstream Gemini generationConfig.thinkingConfig payload.
// If the model does not support thinking config, it returns ("", nil) to avoid 400 Bad Request.
func MapReasoningForModel(model, effort string) (string, map[string]any) {
	if IsGemmaModel(model) {
		return "", nil
	}
	norm, ok := NormalizeReasoningEffort(effort)
	if !ok {
		return "", nil
	}
	base, _ := ParseModelAndEffort(model)

	switch base {
	case ModelHelium, "gemini-4-helium", ModelHydrogen, ModelFlash38, ModelFlash36, ModelFlash3:
		return norm, map[string]any{
			"thinkingLevel": strings.ToUpper(norm),
		}
	case ModelFlashLite35, ModelFlashLite31:
		// Lite models use token budgets; softly map high -> medium budget to prevent 400s.
		budget := 1024
		mapped := "low"
		switch norm {
		case "low":
			budget = 1024
			mapped = "low"
		case "medium", "high":
			budget = 4096
			mapped = "medium"
		}
		return mapped, map[string]any{
			"thinkingBudget": budget,
		}
	default:
		// Unknown models: do not inject unsupported thinkingConfig fields.
		return "", nil
	}
}

// ApplyReasoningToGeminiBody safely sets or removes generationConfig.thinkingConfig
// according to the target model's capabilities.
// For any gemma-* model, thinkingConfig is unconditionally stripped regardless of effort or override.
// For non-gemma models, when override is false and the body already contains thinkingConfig, it leaves it as-is.
func ApplyReasoningToGeminiBody(body []byte, model, effort string, override bool) []byte {
	if len(body) == 0 {
		return body
	}
	if IsGemmaModel(model) {
		return StripThinkingConfig(body)
	}
	if effort == "" {
		return body
	}
	var payload map[string]any
	if err := json.Unmarshal(body, &payload); err != nil {
		return body
	}

	genCfg, _ := payload["generationConfig"].(map[string]any)
	if !override && genCfg != nil {
		if _, hasThinking := genCfg["thinkingConfig"]; hasThinking {
			return body
		}
	}

	_, thinkingCfg := MapReasoningForModel(model, effort)
	if thinkingCfg == nil {
		if override && genCfg != nil {
			delete(genCfg, "thinkingConfig")
			if len(genCfg) == 0 {
				delete(payload, "generationConfig")
			}
			if out, err := json.Marshal(payload); err == nil {
				return out
			}
		}
		return body
	}

	if genCfg == nil {
		genCfg = make(map[string]any)
		payload["generationConfig"] = genCfg
	}
	if prevThinking, ok := genCfg["thinkingConfig"].(map[string]any); ok {
		if inc, hasInc := prevThinking["includeThoughts"]; hasInc {
			if _, exists := thinkingCfg["includeThoughts"]; !exists {
				merged := make(map[string]any, len(thinkingCfg)+1)
				for k, v := range thinkingCfg {
					merged[k] = v
				}
				merged["includeThoughts"] = inc
				thinkingCfg = merged
			}
		}
	}
	genCfg["thinkingConfig"] = thinkingCfg

	out, err := json.Marshal(payload)
	if err != nil {
		return body
	}
	return out
}
