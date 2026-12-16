package com.smartmessages.toolkit.ui

import androidx.compose.runtime.Composable
import com.smartmessages.toolkit.data.Contact
import com.smartmessages.toolkit.data.ContactKind

/** The hidden list of saved names, numbers and accounts. Same look as the menus. */
@Composable
fun ContactsScreen(contacts: List<Contact>, onTap: (Contact) -> Unit) {
    val rows = if (contacts.isEmpty()) listOf(MenuRow("No saved names.", enabled = false, dim = true))
    else contacts.map { c ->
        MenuRow(
            title = c.name,
            subtitle = when (c.kind) {
                ContactKind.PHONE -> c.number
                ContactKind.PAYBILL -> "Paybill ${c.number}" + if (c.account.isNotEmpty()) " \u00B7 account ${c.account}" else ""
                ContactKind.TILL -> "Till ${c.number}"
            },
            onClick = { onTap(c) },
        )
    }
    MenuScreen(subheader = "Saved contacts", rows = rows, onReset = null)
}
