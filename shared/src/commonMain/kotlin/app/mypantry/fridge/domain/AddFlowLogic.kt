package app.mypantry.fridge.domain

/** Outcome of saving the reviewed Add lines. */
sealed interface SaveResult {
    data object Idle : SaveResult
    data object Saving : SaveResult
    data class Saved(val count: Int) : SaveResult
    /** [message] is already user-facing (no raw database text). */
    data class Failed(val message: String) : SaveResult
}

/** Scan and Photo are the camera screens; they never save anything themselves. */
enum class AddStage { Choose, Review, Filing, Scan, Photo, Receipt }

sealed interface AddNext {
    data object Stay : AddNext
    data object BackToReview : AddNext
    data object Close : AddNext
}

/**
 * What the Add flow does next. Closes only after a successful save, and with animation only once
 * the hop has finished; a failure always goes back to Review, where the lines are still there.
 */
fun addFlowNext(stage: AddStage, filingDone: Boolean, result: SaveResult): AddNext = when (result) {
    is SaveResult.Failed -> if (stage == AddStage.Filing) AddNext.BackToReview else AddNext.Stay
    is SaveResult.Saved -> when (stage) {
        AddStage.Filing -> if (filingDone) AddNext.Close else AddNext.Stay
        AddStage.Review -> AddNext.Close
        AddStage.Choose, AddStage.Scan, AddStage.Photo, AddStage.Receipt -> AddNext.Stay
    }
    SaveResult.Saving -> AddNext.Stay
    // Only after process death mid-hop (the result lived in the old process): don't hang on the fridge.
    SaveResult.Idle -> if (stage == AddStage.Filing && filingDone) AddNext.Close else AddNext.Stay
}
