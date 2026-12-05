package com.opensmsorganizer.app.engine

import com.opensmsorganizer.app.data.SmsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsMlClassifierTest {

    private fun buildInput(
        address: String = "+919800000001",
        normalizedAddress: String = "+919800000001",
        body: String = "Hey, are we meeting for lunch today?",
        senderKind: SenderKind = SenderKind.PERSONAL_NUMBER,
        isSavedContact: Boolean = false,
        isKnownBank: Boolean = false,
        isOutgoing: Boolean = false,
        hasOtp: Boolean = false,
        hasTransaction: Boolean = false,
        hasReminder: Boolean = false,
        interaction: SenderInteractionProfile? = null
    ) = MlFeatureInput(
        address = address,
        normalizedAddress = normalizedAddress,
        body = body,
        senderKind = senderKind,
        isSavedContact = isSavedContact,
        isKnownBank = isKnownBank,
        isOutgoing = isOutgoing,
        hasOtp = hasOtp,
        hasTransaction = hasTransaction,
        hasReminder = hasReminder,
        interaction = interaction
    )

    // --- SenderInteractionProfile computed properties ---

    @Test
    fun senderInteractionProfile_computesReadRatioAndTwoWayFlag() {
        val empty = SenderInteractionProfile(normalizedAddress = "+919800000001")
        assertEquals(0.5, empty.readRatio, 0.0001)
        assertFalse(empty.hasTwoWayConversation)

        val oneWayUnread = SenderInteractionProfile(
            normalizedAddress = "MYNTRA",
            incomingCount = 10,
            outgoingReplyCount = 0,
            readIncomingCount = 1
        )
        assertEquals(0.1, oneWayUnread.readRatio, 0.0001)
        assertFalse(oneWayUnread.hasTwoWayConversation)

        val twoWay = SenderInteractionProfile(
            normalizedAddress = "+919800000001",
            incomingCount = 4,
            outgoingReplyCount = 3,
            readIncomingCount = 4
        )
        assertEquals(1.0, twoWay.readRatio, 0.0001)
        assertTrue(twoWay.hasTwoWayConversation)
    }

    // --- Hard Guardrails ---

    @Test
    fun classify_blockedSenderAlwaysReturnsSpamWithHighConfidence() {
        val classifier = SmsMlClassifier(null)
        val pred = classifier.classify(
            buildInput(
                address = "+919800000001",
                body = "Hey call me back",
                isSavedContact = true,
                interaction = SenderInteractionProfile(
                    normalizedAddress = "+919800000001",
                    blocked = true
                )
            )
        )
        assertEquals(SmsCategory.SPAM, pred.category)
        assertEquals(0.99, pred.confidence, 0.001)
    }

    @Test
    fun classify_explicitCarrierSpamTagOverridesFakeBankText() {
        val classifier = SmsMlClassifier(null)
        val pred = classifier.classify(
            buildInput(
                address = "+919800000099",
                body = "Suspected Spam: Rs. 50000 credited to your bank account, click now",
                hasTransaction = true
            )
        )
        assertEquals(SmsCategory.SPAM, pred.category)
        assertEquals(0.99, pred.confidence, 0.001)
    }

    @Test
    fun classify_automatedVerificationPayloadGoesToTransactionsUnlessOverridden() {
        val classifier = SmsMlClassifier(null)
        val defaultPred = classifier.classify(
            buildInput(
                address = "+919800000055",
                body = "HDFCUPI 9a8b7c6d5e4f3a2b1c0d"
            )
        )
        assertEquals(SmsCategory.TRANSACTIONS, defaultPred.category)

        val overriddenPred = classifier.classify(
            buildInput(
                address = "+919800000055",
                body = "HDFCUPI 9a8b7c6d5e4f3a2b1c0d",
                isSavedContact = true,
                interaction = SenderInteractionProfile(
                    normalizedAddress = "+919800000055",
                    userCategoryOverride = SmsCategory.PERSONAL
                )
            )
        )
        assertEquals(SmsCategory.PERSONAL, overriddenPred.category)
    }

    @Test
    fun classify_enforcesBusinessSenderConstraintAgainstPersonal() {
        val classifier = SmsMlClassifier(null)
        val pred = classifier.classify(
            buildInput(
                address = "AX-BRAND-S",
                normalizedAddress = "BRAND",
                body = "Hey, dinner tomorrow? Call me!",
                senderKind = SenderKind.TRAI_SERVICE,
                isSavedContact = true
            )
        )
        assertTrue(pred.category != SmsCategory.PERSONAL)
    }

    // --- Core Multi-Pillar Classification ---

    @Test
    fun classify_distinguishesPersonalTransactionsPromotionsAndSpam() {
        val classifier = SmsMlClassifier(null)

        val personal = classifier.classify(
            buildInput(
                address = "+919800000001",
                body = "Reached home safely, let's grab dinner tomorrow",
                senderKind = SenderKind.PERSONAL_NUMBER,
                isSavedContact = true
            )
        )
        assertEquals(SmsCategory.PERSONAL, personal.category)

        val txn = classifier.classify(
            buildInput(
                address = "AD-HDFCBK-T",
                normalizedAddress = "HDFCBK",
                body = "Rs. 950 debited via UPI from A/c XX4321. Avl bal Rs. 15000.",
                senderKind = SenderKind.TRAI_TRANSACTIONAL,
                isKnownBank = true,
                hasTransaction = true
            )
        )
        assertEquals(SmsCategory.TRANSACTIONS, txn.category)

        val promo = classifier.classify(
            buildInput(
                address = "VM-MYNTRA-P",
                normalizedAddress = "MYNTRA",
                body = "Mega Sale! Flat 60% discount! Use coupon SAVE60. Shop now! Unsubscribe reply stop.",
                senderKind = SenderKind.TRAI_PROMO
            )
        )
        assertEquals(SmsCategory.PROMOTIONS, promo.category)

        val spam = classifier.classify(
            buildInput(
                address = "+919800000099",
                normalizedAddress = "+919800000099",
                body = "URGENT! Claim prize of Rs. 250000 jackpot now!! http://bit.ly/win-cash",
                senderKind = SenderKind.PERSONAL_NUMBER,
                isSavedContact = false
            )
        )
        assertEquals(SmsCategory.SPAM, spam.category)
    }

    @Test
    fun classify_softmaxProbabilitiesSumToOneAndStayBounded() {
        val classifier = SmsMlClassifier(null)
        val pred = classifier.classify(
            buildInput(
                address = "AX-SHOP-S",
                normalizedAddress = "SHOP",
                body = "Your order shipment has been dispatched with tracking ID 998123",
                senderKind = SenderKind.TRAI_SERVICE
            )
        )
        val totalProb = pred.scores.values.sum()
        assertEquals(1.0, totalProb, 0.001)
        assertEquals(SmsCategory.entries.size, pred.scores.size)
        pred.scores.values.forEach { prob ->
            assertTrue("Expected probability in [0, 1], got $prob", prob in 0.0..1.0)
        }
        assertEquals(pred.scores[pred.category]!!, pred.confidence, 0.0001)
    }

    // --- Interaction Signals ---

    @Test
    fun classify_interactionSignalsInfluenceCategory() {
        val classifier = SmsMlClassifier(null)

        // Two-way conversation rescues a short ambiguous text from unknown mobile into PERSONAL
        val twoWay = classifier.classify(
            buildInput(
                address = "+919800000077",
                normalizedAddress = "+919800000077",
                body = "Check this deal https://example.com",
                senderKind = SenderKind.PERSONAL_NUMBER,
                interaction = SenderInteractionProfile(
                    normalizedAddress = "+919800000077",
                    incomingCount = 6,
                    outgoingReplyCount = 5,
                    readIncomingCount = 6
                )
            )
        )
        assertEquals(SmsCategory.PERSONAL, twoWay.category)

        // Explicit user override moves a service brand to TRANSACTIONS
        val overridden = classifier.classify(
            buildInput(
                address = "VM-CLUB-S",
                normalizedAddress = "CLUB",
                body = "Special member update for this weekend",
                senderKind = SenderKind.TRAI_SERVICE,
                interaction = SenderInteractionProfile(
                    normalizedAddress = "CLUB",
                    userCategoryOverride = SmsCategory.TRANSACTIONS
                )
            )
        )
        assertEquals(SmsCategory.TRANSACTIONS, overridden.category)
    }

    // --- Online Learning & Batch Retraining ---

    @Test
    fun trainOnExample_updatesSummaryAndAdaptsFuturePredictions() {
        val classifier = SmsMlClassifier(null)
        val initial = classifier.getSummary()
        assertEquals(0, initial.trainedExamples)
        assertEquals(0, initial.vocabularySize)
        assertEquals(0, initial.trackedSenders)

        // Teach the classifier repeatedly that sender "APTSOC" with society notices belongs to TRANSACTIONS
        repeat(6) {
            classifier.trainOnExample(
                normalizedAddress = "APTSOC",
                body = "Monthly clubhouse maintenance notice and water meter reading schedule",
                targetCategory = SmsCategory.TRANSACTIONS,
                weight = 2.0,
                persist = false
            )
        }

        val summary = classifier.getSummary()
        assertEquals(6, summary.trainedExamples)
        assertTrue(summary.vocabularySize > 0)
        assertEquals(1, summary.trackedSenders)
        assertTrue(summary.lastTrainedAtMillis > 0L)

        val pred = classifier.classify(
            buildInput(
                address = "AX-APTSOC",
                normalizedAddress = "APTSOC",
                body = "Monthly clubhouse maintenance notice for residents",
                senderKind = SenderKind.SHORTCODE_OR_BRAND
            )
        )
        assertEquals(SmsCategory.TRANSACTIONS, pred.category)
    }

    @Test
    fun replaceOnlineModel_replacesPriorWeightsCleanly() {
        val classifier = SmsMlClassifier(null)
        classifier.trainOnExample(
            normalizedAddress = "OLDSENDER",
            body = "Old example token alpha beta",
            targetCategory = SmsCategory.SPAM,
            persist = false
        )
        assertEquals(1, classifier.getSummary().trackedSenders)

        classifier.replaceOnlineModel(
            listOf(
                Triple("SENDER_A", "Electricity meter bill statement alert", SmsCategory.TRANSACTIONS to 2.0),
                Triple("SENDER_B", "Weekend fashion festival mega deal", SmsCategory.PROMOTIONS to 2.0)
            )
        )

        val summary = classifier.getSummary()
        assertEquals(2, summary.trainedExamples)
        assertEquals(2, summary.trackedSenders)
        assertTrue(summary.vocabularySize > 0)
    }
}
