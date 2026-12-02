package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.FriendRequestEntity
import com.example.data.local.entity.MessageEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.repository.YagaRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YagaIsokoReliabilityTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: YagaRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = YagaRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `phonesMatch normalizes format and last 8 digits`() {
        assertTrue(YagaRepository.phonesMatch("+257 79 123 456", "79123456"))
        assertTrue(YagaRepository.phonesMatch("25779123456", "+25779123456"))
        assertFalse(YagaRepository.phonesMatch("+257 79 123 456", "+257 71 999 888"))
        assertFalse(YagaRepository.phonesMatch("", "+257 79 123 456"))
    }

    @Test
    fun `isOwnOutgoingFriendRequest detects self requests across all identifiers`() {
        val sentWithDifferentPhoneFormat = FriendRequestEntity(
            requestId = "req_from_25779111222_to_25771333444",
            senderId = "other_temp_id",
            senderName = "Alice",
            senderPhone = "79111222",
            recipientPhone = "+25771333444",
            isOutgoing = false
        )
        assertTrue(
            YagaRepository.isOwnOutgoingFriendRequest(
                request = sentWithDifferentPhoneFormat,
                currentUserId = "usr_alice",
                currentUserPhoneDigits = "25779111222"
            )
        )

        val trueInboundFromOtherUser = FriendRequestEntity(
            requestId = "req_from_25771333444_to_25779111222",
            senderId = "usr_bob",
            senderName = "Bob",
            senderPhone = "+25771333444",
            recipientPhone = "+25779111222",
            isOutgoing = false
        )
        assertFalse(
            YagaRepository.isOwnOutgoingFriendRequest(
                request = trueInboundFromOtherUser,
                currentUserId = "usr_alice",
                currentUserPhoneDigits = "25779111222"
            )
        )
    }

    @Test
    fun `sendFriendRequest blocks self request and respondFriendRequest blocks accepting outgoing`() = runBlocking {
        val me = UserEntity(
            userId = "usr_alice",
            name = "Alice",
            phone = "+25779111222",
            email = "alice@yaga.bi",
            isOnboarded = true
        )
        db.userDao().insertUser(me)

        // Self-request must be blocked even with stripped country code
        val selfSent = repository.sendFriendRequest("79111222", "Alice")
        assertFalse(selfSent)

        // Valid outgoing request stored with isOutgoing = true
        val validSent = repository.sendFriendRequest("+25771333444", "Bob")
        assertTrue(validSent)

        val requests = db.friendRequestDao().getAllRequests().first()
        assertEquals(1, requests.size)
        val outgoing = requests.first()
        assertTrue(outgoing.isOutgoing)
        assertEquals("PENDING", outgoing.status)

        // Trying to accept own outgoing request must NOT mark it ACCEPTED or create a conversation
        repository.respondFriendRequest(outgoing.requestId, "ACCEPTED")
        val afterAttempt = db.friendRequestDao().getRequestByIdDirect(outgoing.requestId)
        assertNotNull(afterAttempt)
        assertEquals("PENDING", afterAttempt!!.status)
        assertTrue(db.conversationDao().getAllConversationsDirect().isEmpty())

        // Cancelling outgoing request removes it
        repository.respondFriendRequest(outgoing.requestId, "CANCELLED")
        assertEquals(0, db.friendRequestDao().getAllRequests().first().size)
    }

    @Test
    fun `shouldNotifyForIncomingMessage prevents unrequested notifications`() {
        val now = 1_700_000_000_000L
        val onboardedUser = UserEntity(
            userId = "usr_me",
            name = "Alice",
            phone = "+25779111222",
            isOnboarded = true
        )
        val unonboardedUser = onboardedUser.copy(isOnboarded = false)
        val conv = ConversationEntity(
            conversationId = "conv_123",
            participantId = "usr_bob",
            participantName = "Bob",
            participantPhone = "+25771333444"
        )
        val validIncoming = MessageEntity(
            messageId = "msg_1",
            conversationId = "conv_123",
            senderId = "usr_bob",
            text = "Amahoro!",
            mediaType = "NONE",
            timestamp = now + 5_000L,
            status = "SENT",
            isOutgoing = false
        )

        // Valid incoming should notify
        assertTrue(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming,
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )

        // Blocked when un-onboarded
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming,
                conversation = conv,
                currentUser = unonboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )

        // Blocked when viewing active conversation
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming,
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = "conv_123",
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )

        // Blocked during initial conversation sync backfill
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming,
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = true,
                sessionStartedAtMs = now
            )
        )

        // Blocked for own outgoing messages or self senderId
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming.copy(isOutgoing = true),
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming.copy(senderId = "usr_me"),
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )

        // Blocked for CALL, READ, missing conversation, or old pre-session messages
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming.copy(mediaType = "CALL"),
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming.copy(status = "READ"),
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming,
                conversation = null,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )
        assertFalse(
            YagaRepository.shouldNotifyForIncomingMessage(
                message = validIncoming.copy(timestamp = now - 300_000L),
                conversation = conv,
                currentUser = onboardedUser,
                activeConvId = null,
                isInitialConversationSync = false,
                sessionStartedAtMs = now
            )
        )
    }

    @Test
    fun `submitProductReview saves review without creating synthetic OrderEntity`() = runBlocking {
        val buyer = UserEntity(
            userId = "usr_buyer",
            name = "Jean",
            phone = "+25779555666",
            isOnboarded = true
        )
        db.userDao().insertUser(buyer)

        val product = ProductEntity(
            productId = "prod_coffee_1",
            sellerId = "usr_seller",
            sellerName = "Kayanza Shop",
            sellerPhone = "+25771222333",
            title = "Kayanza Coffee",
            description = "Fresh beans",
            price = 20000.0,
            category = "Food & Grocery",
            stockCount = 5
        )
        db.productDao().insertProduct(product)

        repository.submitProductReview(product, 5, "Great coffee!")

        val reviews = db.productReviewDao().getReviewsForProductDirect("prod_coffee_1")
        assertEquals(1, reviews.size)
        assertEquals("Great coffee!", reviews.first().comment)
        assertTrue(db.orderDao().getAllOrdersDirect().isEmpty())
    }

    @Test
    fun `placeOrder decrements stock and keeps inquiry and order chats distinct from DM`() = runBlocking {
        val buyer = UserEntity(
            userId = "usr_buyer",
            name = "Jean",
            phone = "+25779555666",
            isOnboarded = true
        )
        db.userDao().insertUser(buyer)

        val seller = UserEntity(
            userId = "usr_seller",
            name = "Kayanza Shop",
            phone = "+25771222333",
            isOnboarded = true
        )
        val dmId = repository.openOrCreateDirectConversation(seller)

        val product = ProductEntity(
            productId = "prod_coffee_1",
            sellerId = "usr_seller",
            sellerName = "Kayanza Shop",
            sellerPhone = "+25771222333",
            title = "Kayanza Coffee",
            description = "Fresh beans",
            price = 20000.0,
            category = "Food & Grocery",
            stockCount = 5
        )
        db.productDao().insertProduct(product)

        repository.startProductInquiry(product)
        repository.placeOrder(product, quantity = 2)

        val updatedProduct = db.productDao().getProductById("prod_coffee_1")
        assertEquals(3, updatedProduct?.stockCount)

        val allConvs = db.conversationDao().getAllConversationsDirect()
        val ids = allConvs.map { it.conversationId }.toSet()
        assertTrue(ids.contains(dmId))
        assertTrue(ids.contains("shop_inquiry_prod_coffee_1_usr_buyer"))
        assertTrue(ids.contains("conv_order_prod_coffee_1_usr_buyer"))
        assertEquals(3, ids.size)
    }

    @Test
    fun `recordCallMessage never marks outgoing call as READ when recipient is offline`() = runBlocking {
        val me = UserEntity(
            userId = "usr_caller",
            name = "Alice",
            phone = "+25779111222",
            isOnboarded = true
        )
        db.userDao().insertUser(me)

        val offlineFriend = UserEntity(
            userId = "usr_offline_bob",
            name = "Bob",
            phone = "+25779888999",
            lastSeenTimestamp = 0L,
            isOnboarded = true
        )
        val convId = repository.openOrCreateDirectConversation(offlineFriend)

        // Outgoing call that went unanswered while recipient was offline (durationSeconds = 0)
        val unansweredCall = com.example.data.local.entity.CallLogEntity(
            callId = "call_offline_1",
            participantId = offlineFriend.userId,
            participantName = offlineFriend.name,
            participantPhone = offlineFriend.phone,
            timestamp = 1_700_000_100_000L,
            durationSeconds = 0,
            type = "VOICE",
            direction = "OUTGOING"
        )
        repository.recordCallMessage(unansweredCall)

        val messages = db.messageDao().getMessagesForConversation(convId).first()
        assertEquals(1, messages.size)
        val callMsg = messages.first()
        assertEquals("CALL", callMsg.mediaType)
        assertTrue(callMsg.isOutgoing)
        assertEquals("Voice Call (No answer)", callMsg.text)
        assertFalse(callMsg.status == "READ")
        assertFalse(callMsg.status == "DELIVERED")
        assertTrue(callMsg.status == "SENDING" || callMsg.status == "SENT")

        repository.syncLastMessageStateForConversations()
        val convAfter = db.conversationDao().getConversationById(convId)
        assertNotNull(convAfter)
        assertTrue(convAfter!!.isLastMessageOutgoing)
        assertFalse(convAfter.lastMessageStatus == "READ")
        assertFalse(convAfter.lastMessageStatus == "DELIVERED")
        assertTrue(convAfter.lastMessageStatus == "SENDING" || convAfter.lastMessageStatus == "SENT")
    }
}
