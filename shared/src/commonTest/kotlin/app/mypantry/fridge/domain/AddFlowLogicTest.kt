package app.mypantry.fridge.domain

import app.mypantry.fridge.domain.AddStage.Choose
import app.mypantry.fridge.domain.AddStage.Filing
import app.mypantry.fridge.domain.AddStage.Review
import kotlin.test.Test
import kotlin.test.assertEquals

class AddFlowLogicTest {
    private val failed = SaveResult.Failed("x")
    private val saved = SaveResult.Saved(2)

    @Test fun closesOnlyAfterSaveAndHop() {
        assertEquals(AddNext.Stay, addFlowNext(Filing, filingDone = false, saved)) // banner stays up during the hop
        assertEquals(AddNext.Stay, addFlowNext(Filing, filingDone = true, SaveResult.Saving))
        assertEquals(AddNext.Close, addFlowNext(Filing, filingDone = true, saved))
        assertEquals(AddNext.Close, addFlowNext(Review, filingDone = false, saved)) // motion off
    }

    @Test fun failureReturnsToReviewAndNeverCloses() {
        assertEquals(AddNext.BackToReview, addFlowNext(Filing, filingDone = false, failed))
        assertEquals(AddNext.BackToReview, addFlowNext(Filing, filingDone = true, failed))
        assertEquals(AddNext.Stay, addFlowNext(Review, filingDone = false, failed))
    }

    @Test fun idleDoesNothingExceptAfterProcessDeathMidHop() {
        assertEquals(AddNext.Stay, addFlowNext(Choose, false, SaveResult.Idle))
        assertEquals(AddNext.Stay, addFlowNext(Review, false, SaveResult.Idle))
        assertEquals(AddNext.Close, addFlowNext(Filing, true, SaveResult.Idle))
    }
}
