package com.metrolist.shared.ui.branding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.brand_github
import com.metrolist.shared.generated.resources.logo
import com.metrolist.shared.generated.resources.reo_about_me
import com.metrolist.shared.generated.resources.reo_author
import com.metrolist.shared.generated.resources.reo_bio
import com.metrolist.shared.generated.resources.reo_builds
import com.metrolist.shared.generated.resources.reo_discord
import com.metrolist.shared.generated.resources.reo_source
import com.metrolist.shared.generated.resources.reo_venux
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIconsBrand
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

const val REO_REPOSITORY = "https://github.com/Arjun2006-pro/musicreo"
const val REO_BUILDS = "$REO_REPOSITORY/actions/workflows/metrolist-sync.yml"
private const val PROFILE = "https://github.com/Sleepingjassu"
private const val VENUX = "https://discord.gg/PaM23CAucH"
private val lime = Color(0xFFC1FF53)
private val ink = Color(0xFF11130F)

@Composable
internal fun ReoProfile() {
    val uri = LocalUriHandler.current
    Surface(color = lime, contentColor = ink, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AsyncImage(
                    url = "$PROFILE.png?size=192",
                    modifier = Modifier.size(56.dp).clip(CircleShape),
                    shape = CircleShape,
                    error = painterResource(Res.drawable.logo),
                )
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.reo_about_me), style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(Res.string.reo_author), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            Text(stringResource(Res.string.reo_bio), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { runCatching { uri.openUri(PROFILE) } }) {
                    Icon(MetrolistIconsBrand.Github, null, tint = ink, modifier = Modifier.size(18.dp))
                    Text(stringResource(Res.string.brand_github), color = ink, modifier = Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = { runCatching { uri.openUri(VENUX) } }) {
                    Icon(MetrolistIconsBrand.Discord, null, tint = ink, modifier = Modifier.size(18.dp))
                    Text(stringResource(Res.string.reo_venux), color = ink, modifier = Modifier.padding(start = 6.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { runCatching { uri.openUri(REO_REPOSITORY) } }) {
                    Text(stringResource(Res.string.reo_source), color = ink)
                }
                TextButton(onClick = { runCatching { uri.openUri(REO_BUILDS) } }) {
                    Text(stringResource(Res.string.reo_builds), color = ink)
                }
            }
        }
    }
}

@Composable
internal fun ReoDiscordHeader(status: String) {
    val uri = LocalUriHandler.current
    Surface(color = ink, contentColor = Color.White, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(Res.drawable.logo), null, Modifier.size(44.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.reo_discord), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(status, color = lime, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { runCatching { uri.openUri(VENUX) } }) {
                    Text(stringResource(Res.string.reo_venux), color = Color.White)
                }
            }
            Icon(MetrolistIconsBrand.Discord, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}
