package com.adabala.parichayalu

import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Publisher
import com.adabala.parichayalu.ui.Face
import com.adabala.parichayalu.ui.Field
import com.adabala.parichayalu.ui.LockGate
import com.adabala.parichayalu.ui.ParichayaluTheme
import com.adabala.parichayalu.ui.TopBar
import com.adabala.parichayalu.ui.room
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Another app asked the person to choose someone. Only what is already shared can be handed over. */
class PickActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)
        val kind = intent.type ?: intent.resolveType(this)
        val wantsNumber = kind == Phone.CONTENT_TYPE || kind == Phone.CONTENT_ITEM_TYPE
        val wantsEmail = kind == Email.CONTENT_TYPE || kind == Email.CONTENT_ITEM_TYPE
        val today = LocalDate.now().toString()

        // each choice is a person, or one of their numbers or emails
        fun choices(c: Contact): List<Pair<String?, String>> {
            val shared = Publisher.view(c, today) ?: return emptyList()
            return when { wantsNumber -> shared.phones.map { it.value to it.value }; wantsEmail -> shared.emails.map { it.value to it.value }; else -> listOf(null to (shared.phones.firstOrNull()?.value ?: "")) }
        }

        setContent {
            ParichayaluTheme(model.look, model.hue, model.mode, model.close.map { it.id }) {
                var query by remember { mutableStateOf("") }
                val rows = remember(model.people, query) { if (!model.sharing) emptyList() else model.find(query).flatMap { c -> choices(c).map { c to it } } }
                LockGate(model) { Scaffold(topBar = { TopBar("Choose someone", ::finish, close = true) }) { pad ->
                    Column(Modifier.room(pad).fillMaxSize()) {
                        if (model.sharing) Field("Find anyone", query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        LazyColumn(Modifier.weight(1f)) {
                            if (model.ready && rows.isEmpty()) item { Text(if (model.sharing) "Nobody here can be shared with this app." else "Turn on \"Share names with other apps\" in Parichayalu's settings first.", Modifier.padding(16.dp)) }
                            items(rows) { (c, choice) -> ListItem({ Text(c.label) }, Modifier.clickable { answer(c.id, choice.first) }, supportingContent = { Text(choice.second) }, leadingContent = { Face(c, 40.dp, model.teluguLetters) }) }
                        }
                    }
                } }
            }
        }
    }

    private fun answer(id: String, value: String?) = lifecycleScope.launch {
        model.addressFor(id, value)?.let { setResult(RESULT_OK, Intent().setData(it).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        finish()
    }
}
