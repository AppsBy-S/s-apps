package io.github.appsbys.contacts.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Star as StarFilled
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Icons used by Contacts. Same style as SIcons (outlined, filled when selected);
 * kept local while other apps are being added, can move to core-design later.
 */
internal object ContactsIcons {
    val Add: ImageVector = Icons.Outlined.PersonAdd
    val Address: ImageVector = Icons.Outlined.Place
    val Back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
    val Birthday: ImageVector = Icons.Outlined.Cake
    val Call: ImageVector = Icons.Outlined.Call
    val Close: ImageVector = Icons.Outlined.Close
    val Company: ImageVector = Icons.Outlined.Business
    val Contacts: ImageVector = Icons.Outlined.Contacts
    val Delete: ImageVector = Icons.Outlined.Delete
    val Dropdown: ImageVector = Icons.Outlined.ArrowDropDown
    val Edit: ImageVector = Icons.Outlined.Edit
    val Email: ImageVector = Icons.Outlined.Email
    val Message: ImageVector = Icons.AutoMirrored.Outlined.Message
    val More: ImageVector = Icons.Outlined.MoreVert
    val Note: ImageVector = Icons.AutoMirrored.Outlined.Notes
    val Person: ImageVector = Icons.Outlined.Person
    val Remove: ImageVector = Icons.Outlined.RemoveCircleOutline
    val Search: ImageVector = Icons.Outlined.Search
    val Share: ImageVector = Icons.Outlined.Share
    val Star: ImageVector = Icons.Outlined.StarBorder
    val Starred: ImageVector = Icons.Filled.StarFilled
    val Website: ImageVector = Icons.Outlined.Language
}
