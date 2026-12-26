package com.adabala.parichayalu.core

/**
 * People kept only for reference. Being archived is written as a group, so it survives every backup, export and import, and
 * anyone who already had a group of this name is archived without doing anything. Their other groups are left on them, unseen,
 * so that restoring someone puts them back exactly where they were.
 */
const val ARCHIVED = "Archived"
private val SAME = setOf("archived", "archive", "archives")
fun isArchive(group: String) = group.trim().lowercase() in SAME
val Contact.archived: Boolean get() = groups.any(::isArchive)
fun Contact.archive(): Contact = if (archived) this else copy(groups = groups + ARCHIVED)
fun Contact.restore(): Contact = copy(groups = groups.filterNot(::isArchive))
