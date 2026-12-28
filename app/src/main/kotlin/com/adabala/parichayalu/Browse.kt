package com.adabala.parichayalu

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.adabala.parichayalu.core.Order
import com.adabala.parichayalu.core.Trait

/** Where the person is in People. Kept outside the screen, so opening someone and coming back loses nothing. */
class Browse(group: String?, var focus: Boolean = false, only: Pair<String, Set<String>>? = null) {
    var query by mutableStateOf("")
    var group by mutableStateOf(group)
    /** Inside a group that divides itself: Plumber, then KPHB. */
    var path by mutableStateOf(emptyList<String>())
    /** Chosen from what the people here have: Work is Plumber. It belongs to one group, so another group starts afresh. */
    var picks by mutableStateOf(emptySet<com.adabala.parichayalu.core.Pick>())
    var traits by mutableStateOf(emptySet<Trait>())
    var order by mutableStateOf(Order.NAME)
    var picked by mutableStateOf(emptySet<String>())
    /** A particular few, such as "Numbers with no name". */
    var only by mutableStateOf(only)
    /** What Medha answered, and the words it answered. */
    var answer by mutableStateOf<Pair<String, com.adabala.parichayalu.core.Brain.Answer>?>(null)
    val list = LazyListState()
}
