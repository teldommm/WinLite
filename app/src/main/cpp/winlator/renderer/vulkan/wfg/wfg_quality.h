#pragma once
#include <cstdint>

constexpr uint32_t WFG_PERFORMANCE_PRESET = 50;

// Map the stored preset IDs (50, 70, 100) to the shorter side of the optical flow image.
constexpr uint32_t wfgFlowSide(uint32_t quality) {
    if (quality == WFG_PERFORMANCE_PRESET) return 180;
    if (quality == 100) return 250;
    return 220;
}
