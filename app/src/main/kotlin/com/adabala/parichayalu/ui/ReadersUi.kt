@file:OptIn(ExperimentalMaterial3Api::class)

package com.adabala.parichayalu.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.data.Keeper
import com.adabala.parichayalu.data.Reader
import com.adabala.parichayalu.data.Readers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which apps may see the people shared from here, and who else keeps contacts on this phone. */
@Composable
fun ReadersScreen(m: AppModel) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    var look by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { look++; onPauseOrDispose { } } // check again after a visit to Settings
    val mayRead = m.allowed(Manifest.permission.READ_CONTACTS)
    val all by produceState<Pair<List<Reader>, List<Keeper>>?>(null, look) { value = withContext(Dispatchers.IO) { val r = Readers(ctx.applicationContext); r.apps() to if (mayRead) runCatching { r.keepers() }.getOrDefault(emptyList()) else emptyList() } }
    fun visit(i: Intent) { runCatching { ctx.startActivity(i) }.onFailure { m.notice = Notice("This phone keeps that somewhere else in Settings") } }
    Scaffold(topBar = { TopBar("Who can see contacts", m::back) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item { Panel { Column(Modifier.padding(16.dp)) {
                Text(if (m.sharing) "${m.sharedCount ?: "Your"} people are shared" else "Nobody is shared", style = Type.strong, color = c.ink)
                Text(if (m.sharing) "No app can open this book. The apps below can read the copy in the phone's own contacts: names and numbers, and email, work and address for anyone you share in full. Notes, groups, reminders and private people are never in it."
                    else "No app can open this book. The apps below can read only what is in the phone's own contacts, from other places.", style = Type.body, color = c.soft, modifier = Modifier.padding(top = 6.dp))
            } } }
            val (apps, keepers) = all ?: return@LazyColumn
            fun group(title: String, list: List<Reader>) { if (list.isNotEmpty()) item { Section(title) { list.forEach { a ->
                ListItem({ Text(a.name) }, Modifier.clickable(role = Role.Button) { visit(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.pkg, null))) },
                    supportingContent = { Text((if (a.internet) "Can use the internet" else "No internet") + if (a.cameWithPhone) ". Came with the phone" else "") }, leadingContent = { Mark(if (a.changes) Glyph.EDIT else Glyph.PERSON, Rainbow[(a.pkg.hashCode() and 0xffff) % Rainbow.size].fill) }, colors = Clear)
            } } } }
            group("Can read and change them", apps.filter { it.changes }); group("Can only read them", apps.filter { !it.changes })
            item { Text(if (apps.isEmpty()) "No other app has leave to read contacts." else "To stop one, tap it, then Permissions, Contacts, Don't allow. System services without an icon may not be listed.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
            item { Section("When did they look?") { Go("Open the phone's privacy settings", "Android doesn't let one app see what another has read, but it keeps its own record there", Glyph.HISTORY, { visit(Intent(Settings.ACTION_PRIVACY_SETTINGS)) }) } }
            if (keepers.isNotEmpty()) item { Section("Where the phone's contacts are kept") { keepers.forEach { k -> ListItem({ Text(k.name) }, trailingContent = { Text("${k.people}", style = Type.label, color = c.soft) }, colors = Clear) } }
                Text("The same person can be in more than one.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
        }
    }
}
