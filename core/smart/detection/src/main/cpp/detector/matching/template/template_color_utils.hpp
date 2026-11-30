/*
 * Copyright (C) 2026 Kevin Buzeau
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
#ifndef KLICK_R_TEMPLATE_COLOR_UTILS_HPP
#define KLICK_R_TEMPLATE_COLOR_UTILS_HPP

#include <cmath>

namespace smartautoclicker {

    /**
     * Pure C++ HSV mean color difference calculation for TemplateMatcher, shared with native unit tests.
     * Supports dim-tolerant V-channel weighting when structural correlation is near-perfect (>= 0.97),
     * preventing false drops under uniform semi-transparent loading overlays while strictly preserving
     * H and S discrimination between differently colored buttons.
     */
    class TemplateColorUtils {
    public:
        static constexpr double DIM_TOLERANT_MIN_CONFIDENCE = 0.97;
        static constexpr double DIM_TOLERANT_V_WEIGHT = 0.5;

        static double computeColorDiff(
                double imageH,
                double imageS,
                double imageV,
                double conditionH,
                double conditionS,
                double conditionV,
                double vWeight = 1.0) {
            // Compute shortest arc distance (H channel is circular [0, 180] in OpenCV)
            double hDiff = std::abs(imageH - conditionH);
            if (hDiff > 90.0) hDiff = 180.0 - hDiff;

            // S and V channels are linear [0, 255]
            const double sDiff = std::abs(imageS - conditionS);
            const double vDiff = std::abs(imageV - conditionV);

            // Normalize each channel to [0, 100] then average (with optional half-weight on V)
            return ((hDiff / 90.0) + (sDiff / 255.0) + (vWeight * (vDiff / 255.0))) * (100.0 / 3.0);
        }

        static double computeEffectiveColorDiff(
                double imageH,
                double imageS,
                double imageV,
                double conditionH,
                double conditionS,
                double conditionV,
                double structuralConfidence) {
            const double vWeight = (structuralConfidence >= DIM_TOLERANT_MIN_CONFIDENCE)
                    ? DIM_TOLERANT_V_WEIGHT
                    : 1.0;
            return computeColorDiff(imageH, imageS, imageV, conditionH, conditionS, conditionV, vWeight);
        }
    };

} // namespace smartautoclicker

#endif //KLICK_R_TEMPLATE_COLOR_UTILS_HPP
