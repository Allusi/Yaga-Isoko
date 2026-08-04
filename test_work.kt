import androidx.work.*
import android.provider.ContactsContract
import java.util.concurrent.TimeUnit
fun test() {
    val c = Constraints.Builder().addContentUriTrigger(ContactsContract.Contacts.CONTENT_URI, true).build()
    PeriodicWorkRequestBuilder<androidx.work.Worker>(12, TimeUnit.HOURS).setConstraints(c).build()
}
