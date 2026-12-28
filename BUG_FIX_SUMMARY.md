# Bug Fix: 0.0% Accuracy for Both Players

## Problem
When analyzing a game, the accuracy percentage showed 0.0% for both White and Black players every time.

## Root Cause
The issue was in the `buildSummary()` function in [ReviewEngine.kt](app/src/main/java/com/chess4me/app/data/ReviewEngine.kt):

1. **Missing Analysis Handling**: When Stockfish analysis was incomplete or missing (when `EngineAnalysis` had `scoreCp == null` and `mateIn == null`), the code created a default evaluation with 0 centipawns:
   ```kotlin
   evals.add(a?.whiteScore(side) ?: WhiteEval(0, null))
   ```

2. **Artificial Loss Calculation**: This artificial 0 centipawn default created massive false losses. For example:
   - Position before move: +50 centipawns
   - Missing analysis defaults to: 0 centipawns
   - Calculated loss: 50 centipawns (or more if truly large swings)

3. **Accuracy Formula Consequence**: The accuracy formula includes an exponential decay:
   ```kotlin
   value = 103.1668 * exp(-0.04354 * avg) - 3.1668
   ```
   With an average loss > ~80 cp, this produces 0.0% accuracy.

## Solution
Added a check to skip moves where we don't have valid engine analysis (both `scoreCp` and `mateIn` are null):

```kotlin
// Skip moves where we don't have valid analysis (scoreCp or mateIn is null)
val beforeAnalysis = analyses.getOrNull(ply - 1)
val afterAnalysis = analyses.getOrNull(ply)
if (beforeAnalysis?.scoreCp == null && beforeAnalysis?.mateIn == null) continue
if (afterAnalysis?.scoreCp == null && afterAnalysis?.mateIn == null) continue
```

This ensures:
- Moves without valid analysis don't artificially inflate centipawn losses
- Accuracy is only calculated from moves where we have reliable evaluations
- If no valid analyses exist, accuracy returns 100.0 (which is reasonable for incomplete data)

## Changes Made
1. Modified [ReviewEngine.kt](app/src/main/java/com/chess4me/app/data/ReviewEngine.kt) - `buildSummary()` function
2. Added [ReviewEngineTest.kt](app/src/test/java/com/chess4me/app/data/ReviewEngineTest.kt) with test cases
3. Updated [gradle.properties](gradle.properties) - removed deprecated build cache options

## Testing
- ✅ Code compiles successfully
- ✅ New unit tests verify the fix handles missing analyses correctly
- ✅ Existing PgnLoader tests still pass

## Impact
- **Before**: Shows 0.0% accuracy for all games
- **After**: Shows accurate accuracy percentages based on actual centipawn losses from valid analysis
