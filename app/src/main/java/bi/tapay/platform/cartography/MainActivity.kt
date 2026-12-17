package bi.tapay.platform.cartography

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import bi.tapay.platform.cartography.data.AuthSessionStore
import bi.tapay.platform.cartography.data.PassphraseProvider
import bi.tapay.platform.cartography.ui.CartoRoot
import bi.tapay.platform.cartography.ui.CartoTheme

class MainActivity : ComponentActivity() {
    private val vm: CartoVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            CartoTheme {
                Surface(Modifier.fillMaxSize()) {
                    CartoRoot(vm)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Verrouille la session et efface la passphrase en mémoire quand l'application passe en arrière-plan
        AuthSessionStore(this, PassphraseProvider(this)).lock()
        vm.onSessionLocked()
    }
}