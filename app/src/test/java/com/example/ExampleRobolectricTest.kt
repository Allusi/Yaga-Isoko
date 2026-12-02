package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.ui.viewmodel.BidSubmissionViewModel
import com.example.ui.viewmodel.BidSubmissionUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Yaga Isoko", appName)
  }

  @Test
  fun `viewModel initial state is Idle`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = BidSubmissionViewModel(app)
    assertEquals(BidSubmissionUiState.Idle, viewModel.uiState.value)
  }

  @Test
  fun `viewModel validates bid price is greater than zero`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = BidSubmissionViewModel(app)
    viewModel.submitBid(productId = "non_existent_product", bidPrice = 0.0)
    
    val state = viewModel.uiState.value
    assertTrue(state is BidSubmissionUiState.Error)
    assertEquals("Bid price must be greater than zero", (state as BidSubmissionUiState.Error).message)
  }
}

