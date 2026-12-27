package app.tealspoon

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Startpunkt für den automatischen Durchlauf. Füllt nur eine leere App. */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val repo = (application as TealspoonApp).repo
            withContext(Dispatchers.Default) {
                if (repo.dao.allProducts().isEmpty() && repo.dao.profileNow() == null) Demo.fill(repo)
                if (intent.getBooleanExtra("roundtrip", false)) Log.i("Tealspoon", "ROUNDTRIP " + Demo.roundtrip(applicationContext))
            }
            startActivity(Intent(this@DemoActivity, MainActivity::class.java))
            finish()
        }
    }
}
