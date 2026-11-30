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

#include <cmath>
#include <iostream>
#include <string>
#include <vector>

#include "../../main/cpp/detector/matching/template/template_color_utils.hpp"
#include "../../main/cpp/detector/matching/text/ocr_frame_cache.hpp"
#include "../../main/cpp/detector/matching/text/text_matching_core.hpp"

using namespace smartautoclicker;

namespace {

    int failures = 0;

    void expectTrue(bool cond, const std::string& msg) {
        if (!cond) {
            std::cerr << "[FAIL] " << msg << "\n";
            ++failures;
        }
    }

    void expectEqInt(int actual, int expected, const std::string& msg) {
        if (actual != expected) {
            std::cerr << "[FAIL] " << msg << ": expected=" << expected << " actual=" << actual << "\n";
            ++failures;
        }
    }

    bool evaluateTextMatch(
            const std::string& recognizedText,
            const std::string& targetText,
            int threshold,
            bool cyrillicMode = true)
    {
        const auto normTarget = TextMatchingCore::decodeAndNormalizeUtf8(targetText, true, cyrillicMode);
        const auto normRecognized = TextMatchingCore::decodeAndNormalizeUtf8(recognizedText, true, cyrillicMode);
        if (normTarget.empty()) return false;

        const float effectiveMinSim = TextMatchingCore::getEffectiveMinSimilarity(normTarget.size(), threshold);
        const float score = TextMatchingCore::bestSubstringSimilarity(normRecognized, normTarget, effectiveMinSim) * 100.f;
        return TextMatchingCore::isTextScoreDetected(score, threshold);
    }

    void testTextMatcherThresholdFix() {
        // Target "Долину" (6 codepoints), threshold = 20 => requires >= 80%
        expectEqInt(TextMatchingCore::getRequiredScorePercent(20), 80, "threshold=20 => requiredScore=80");
        expectEqInt(TextMatchingCore::getRequiredScorePercent(35), 65, "threshold=35 => requiredScore=65");
        expectEqInt(TextMatchingCore::getRequiredScorePercent(0), 100, "threshold=0 => requiredScore=100");
        expectEqInt(TextMatchingCore::getRequiredScorePercent(120), 1, "threshold=120 clamped to 1");

        expectTrue(
                !evaluateTextMatch("Оттолкнул Селену.", "Долину", 20, true),
                "threshold=20 (80%): 'Долину' must NOT match 'Оттолкнул Селену.'");

        expectTrue(
                !evaluateTextMatch("(Оттолкнул Селену.)", "Долину", 20, true),
                "threshold=20 (80%): 'Долину' must NOT match '(Оттолкнул Селену.)'");

        expectTrue(
                evaluateTextMatch("Хочу лучше узнать Долину.", "Долину", 20, true),
                "threshold=20 (80%): 'Долину' MUST match 'Хочу лучше узнать Долину.' (100%)");

        // Target "Долину", threshold = 35 => requires >= 65%
        // "Доnиhy" after y->у has 2 edits out of 6 => 66.7% >= 65%
        expectTrue(
                evaluateTextMatch("Доnиhy", "Долину", 35, true),
                "threshold=35 (65%): 'Долину' MUST match 'Доnиhy' (66.7%)");

        // Same 66.7% match must be rejected when threshold = 20 (80% required)
        expectTrue(
                !evaluateTextMatch("Доnиhy", "Долину", 20, true),
                "threshold=20 (80%): 'Долину' must NOT match 'Доnиhy' (66.7% < 80%)");
    }

    struct FakeBlock {
        std::string text;
        float confidence;
    };

    void testOcrFrameCache() {
        OcrFrameCache<FakeBlock> cache;
        int pass1Calls = 0;
        int pass2Calls = 0;

        auto runOcrPass = [&](const std::string& modelId, int x, int y, int w, int h, bool enhanced)
                -> const std::vector<FakeBlock>& {
            const OcrCacheKey key{modelId, x, y, w, h, enhanced};
            return cache.getOrCompute(key, [&]() -> std::vector<FakeBlock> {
                if (!enhanced) {
                    ++pass1Calls;
                    return {{"Оттолкнул Селену.", 0.92f}};
                } else {
                    ++pass2Calls;
                    return {{"Оттолкнул Селену.", 0.95f}};
                }
            });
        };

        // Simulate 10 ON_TEXT_DETECTED misses on the same (modelId, detectionArea) in 1 frame:
        // each checks Pass 1, misses, then checks Pass 2.
        for (int i = 0; i < 10; ++i) {
            const auto& p1 = runOcrPass("CYRILLIC", 100, 500, 880, 900, false);
            expectTrue(!p1.empty(), "Pass 1 cached blocks non-empty");
            const auto& p2 = runOcrPass("CYRILLIC", 100, 500, 880, 900, true);
            expectTrue(!p2.empty(), "Pass 2 cached blocks non-empty");
        }

        expectEqInt(pass1Calls, 1, "10 matchText calls on same frame+ROI run Pass 1 exactly once");
        expectEqInt(pass2Calls, 1, "10 matchText misses on same frame+ROI run Pass 2 exactly once");

        // Simulate readText() on the exact same (modelId, detectionArea) — must reuse Pass 1 cache!
        const auto& readBlocks = runOcrPass("CYRILLIC", 100, 500, 880, 900, false);
        expectEqInt(pass1Calls, 1, "readText on same frame+ROI reuses cached Pass 1 blocks");
        expectTrue(readBlocks.size() == 1 && readBlocks[0].text == "Оттолкнул Селену.", "Cached content preserved");

        // Different ROI must not collide
        runOcrPass("CYRILLIC", 100, 200, 400, 100, false);
        expectEqInt(pass1Calls, 2, "Different detectionArea triggers fresh Pass 1 OCR");

        // Different modelId must not collide
        runOcrPass("LATIN", 100, 500, 880, 900, false);
        expectEqInt(pass1Calls, 3, "Different modelId triggers fresh Pass 1 OCR");

        // New frame clears cache (Detector::setScreenImage -> textMatcher->clearFrameCache())
        cache.clear();
        expectEqInt(static_cast<int>(cache.size()), 0, "Cache empty after clear()");
        runOcrPass("CYRILLIC", 100, 500, 880, 900, false);
        expectEqInt(pass1Calls, 4, "After clear(), next call runs fresh OCR");
    }

    void testTemplateMatcherDimTolerance() {
        // Case 1: White arrow '<' (H=0, S=0, V=240) under uniform 0.55x dimming spinner (H=0, S=0, V=132)
        const double condH = 0.0, condS = 0.0, condV = 240.0;
        const double dimmedH = 0.0, dimmedS = 0.0, dimmedV = condV * 0.55; // 132.0

        const double normalDiff = TemplateColorUtils::computeColorDiff(
                dimmedH, dimmedS, dimmedV, condH, condS, condV, 1.0);
        const double dimTolerantDiff = TemplateColorUtils::computeEffectiveColorDiff(
                dimmedH, dimmedS, dimmedV, condH, condS, condV, 0.997);

        expectTrue(dimTolerantDiff < normalDiff, "Dim-tolerant color diff reduces V-only penalty when conf >= 0.97");
        expectTrue(dimTolerantDiff <= 20.0, "0.55x dimmed white arrow passes threshold=20");
        expectTrue(dimTolerantDiff <= 10.0, "0.55x dimmed white arrow passes strict threshold=10 (7.06% <= 10%)");

        // Even heavier 0.40x dimming (V=240 -> 96) passes threshold=20 when conf >= 0.97
        const double heavyDimDiff = TemplateColorUtils::computeEffectiveColorDiff(
                0.0, 0.0, 240.0 * 0.40, condH, condS, condV, 0.995);
        expectTrue(heavyDimDiff <= 20.0, "0.40x dimmed white arrow passes threshold=20");

        // Case 2: Blue button vs Orange button of identical shape (even at conf=0.995) MUST NOT match!
        const double blueVsOrangeDiff = TemplateColorUtils::computeEffectiveColorDiff(
                15.0, 220.0, 220.0,   // Orange button
                110.0, 200.0, 200.0,  // Blue button
                0.995);
        expectTrue(blueVsOrangeDiff > 20.0, "Blue button vs Orange button rejected even at conf=0.995");

        // Case 3: Below 0.97 structural confidence, standard full-weight V diff applies unchanged
        const double lowConfDiff = TemplateColorUtils::computeEffectiveColorDiff(
                dimmedH, dimmedS, dimmedV, condH, condS, condV, 0.92);
        expectTrue(std::abs(lowConfDiff - normalDiff) < 1e-6, "conf < 0.97 keeps standard color diff");
    }

} // namespace

int main() {
    testTextMatcherThresholdFix();
    testOcrFrameCache();
    testTemplateMatcherDimTolerance();

    if (failures > 0) {
        std::cerr << failures << " test(s) failed.\n";
        return 1;
    }

    std::cout << "All C++ OCR/Template v4 unit tests passed!\n";
    return 0;
}
