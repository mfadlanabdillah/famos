package id.famos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Text("FamOS") }
    }

    companion object {
        const val EXTRA_REF_TYPE = "ref_type"
        const val EXTRA_REF_ID = "ref_id"
    }
}
