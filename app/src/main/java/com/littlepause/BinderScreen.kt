package com.littlepause

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * a abinha do binder, casa própria desde a reorganização:
 * o binder decorável primeiro (a estrela), depois a coleção
 * e a wishlist. as metinhas ficaram só com as metinhas.
 */
@Composable
internal fun BinderScreen(prefs: SharedPreferences) {
    var collection by remember { mutableStateOf(loadCollection(prefs)) }
    var wishlist by remember { mutableStateOf(loadWishlist(prefs)) }
    var wishlistFilter by remember { mutableStateOf(WishlistFilter.Missing) }
    var wishlistSort by remember { mutableStateOf(loadCardSort(prefs)) }

    // relê ao entrar na aba: pacotinho aberto nas metas entra aqui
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
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Text(
                    "toca na capa pra abrir · arrasta pra girar 𖹭",
                    color = DiaryMuted, fontSize = 11.sp
                )
            }
        }

        item { DecorativeBinder(prefs = prefs, collection = collection) }

        item {
            Binder(
                prefs = prefs,
                collection = collection,
                wishlist = wishlist,
                onToggleWishlist = { cardId ->
                    wishlist = toggleWishlist(prefs, cardId)
                }
            )
        }

        wishlistSection(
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
