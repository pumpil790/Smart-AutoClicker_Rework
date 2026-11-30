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
#ifndef KLICK_R_OCR_FRAME_CACHE_HPP
#define KLICK_R_OCR_FRAME_CACHE_HPP

#include <cstddef>
#include <map>
#include <string>
#include <tuple>
#include <utility>
#include <vector>

namespace smartautoclicker {

    /**
     * Cache key for per-frame OCR recognition results.
     * Uniquely identifies an OCR pass by recognition model, detection ROI, and preprocessing pass.
     */
    struct OcrCacheKey {
        std::string modelId;
        int x;
        int y;
        int width;
        int height;
        bool enhanced; // false = Pass 1 (original RGB), true = Pass 2 (inverted + CLAHE)

        bool operator<(const OcrCacheKey& other) const {
            return std::tie(modelId, x, y, width, height, enhanced) <
                   std::tie(other.modelId, other.x, other.y, other.width, other.height, other.enhanced);
        }
    };

    /**
     * Per-frame cache storing recognized text blocks per (modelId, detectionArea, enhanced).
     * Cleared whenever a new screen frame is loaded in Detector::setScreenImage().
     */
    template <typename BlockT>
    class OcrFrameCache {
    private:
        std::map<OcrCacheKey, std::vector<BlockT>> entries;

    public:
        void clear() {
            entries.clear();
        }

        size_t size() const {
            return entries.size();
        }

        template <typename ComputeFn>
        const std::vector<BlockT>& getOrCompute(const OcrCacheKey& key, ComputeFn&& compute) {
            auto it = entries.find(key);
            if (it != entries.end()) {
                return it->second;
            }

            std::vector<BlockT> blocks = compute();
            return entries.emplace(key, std::move(blocks)).first->second;
        }
    };

} // namespace smartautoclicker

#endif //KLICK_R_OCR_FRAME_CACHE_HPP
