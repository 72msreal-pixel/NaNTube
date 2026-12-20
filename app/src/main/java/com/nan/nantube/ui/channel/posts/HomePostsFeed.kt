package com.nan.nantube.ui.channel.posts

import com.nan.nantube.data.Account
import com.nan.nantube.data.Paged
import com.nan.nantube.data.PostItem
import com.nan.nantube.data.PostsRepository
import com.nan.nantube.ui.PagedFeed

class HomePostsFeed {
    private val states = HashMap<String, PostState>()

    val paged = PagedFeed<PostItem>(
        first = { account, _ -> fetch(account, null) },
        more = { account, token -> fetch(account, token) },
        keyOf = { it.id }
    )

    internal fun state(post: PostItem): PostState = states.getOrPut(post.id) { PostState(post) }

    private suspend fun fetch(account: Account?, token: String?): Paged<PostItem> {
        val page = PostsRepository.home(token, account)
        return Paged(page.items, page.continuation)
    }
}
