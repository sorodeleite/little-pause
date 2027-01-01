package com.littlepause

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * a abinha do binder, com três lugares bem separados e botão
 * grande pra cada um, sem confusão: o binder decorável, a
 * coleção (o que ela já tem) e a wishlist (o que ela quer,
 * coraçãozinho pra marcar). só um aparece de cada vez.
 */
private enum class BinderSection { Binder, Collection, Wishlist }

@Composable
internal fun BinderScreen(prefs: SharedPreferences) {
    var collection by remember { mutableStateOf(loadCollection(prefs)) }
    var wishlist by remember { mutableStateOf(loadWishlist(prefs)) }
    var wishlistFilter by remember { mutableStateOf(WishlistFilter.Missing) }
    var wishlistSort by remember { mutableStateOf(loadCardSort(prefs)) }
    var section by remember { mutableStateOf(BinderSection.Binder) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        collection = loadCollection(prefs)
        wishlist = loadWishlist(prefs)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().diaryArgyle().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 34.dp)
    ) {
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "meu binder",
                    color = DiaryBrown, fontSize = 29.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Text(
                    "toca na capa pra abrir · arrasta pra girar 𖹭",
                    color = DiaryMuted, fontSize = 11.sp
                )
            }
        }

        // os três botões grandes e separados
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(
                    BinderSection.Binder to "binder ✿",
                    BinderSection.Collection to "coleção (${collection.values.sum()})",
                    BinderSection.Wishlist to "wishlist 𖹭 (${wishlist.size})"
                ).forEach { (candidate, label) ->
                    val selected = section == candidate
                    Text(
                        label,
                        color = if (selected) Color.White else DiaryBrown,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).clip(CircleShape)
                            .background(if (selected) DiaryRose else Color.White, CircleShape)
                            .border(1.dp, if (selected) DiaryRose else DiaryLine, CircleShape)
                            .clickable { section = candidate }
                            .padding(horizontal = 8.dp, vertical = 13.dp)
                    )
                }
            }
        }

        when (section) {
            BinderSection.Binder -> item {
                DecorativeBinder(prefs = prefs, collection = collection)
            }
            BinderSection.Collection -> item {
                Binder(
                    prefs = prefs,
                    collection = collection,
                    wishlist = wishlist,
                    onToggleWishlist = { cardId ->
                        wishlist = toggleWishlist(prefs, cardId)
                    }
                )
            }
            BinderSection.Wishlist -> wishlistSection(
                collection = collection,
                wishlist = wishlist,
                filter = wishlistFilter,
                onFilterChange = { wishlistFilter = it },
                sort = wishlistSort,
                onSortChange = { chosen ->
                    wishlistSort = chosen
                    saveCardSort(prefs, chosen)
                },
                onToggleWishlist = { cardId ->
                    wishlist = toggleWishlist(prefs, cardId)
                }
            )
        }
    }
}
