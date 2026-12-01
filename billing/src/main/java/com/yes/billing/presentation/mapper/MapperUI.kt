package com.yes.billing.presentation.mapper

import com.yes.billing.domain.model.ProductInfo
import com.yes.billing.domain.model.SubscriptionStatus
import com.yes.billing.presentation.model.BillingUI
import com.yes.billing.presentation.model.ProductUI

class MapperUI {
    fun map(status: SubscriptionStatus, products: List<ProductInfo>): BillingUI {
        val sortedProducts = products.sortedBy { product ->
            val id = product.productId.lowercase()
            val title = product.title.lowercase()
            when {
                id.contains("month") || id.contains("mes") || title.contains("месяц") || title.contains("month") -> 0
                id.contains("year") || id.contains("god") || title.contains("год") || title.contains("year") -> 1
                id.contains("lifetime") || id.contains("forever") || id.contains("navsegda") || title.contains("навсегда") || title.contains("lifetime") -> 2
                else -> 3
            }
        }

        val productList = sortedProducts.map {
            val defaultTitle = when {
                it.productId.contains("lifetime", ignoreCase = true) -> "Навсегда (Lifetime)"
                it.productId.contains("year", ignoreCase = true) || it.productId.contains("god", ignoreCase = true) -> "Годовая подписка"
                else -> "Ежемесячная подписка"
            }
            val defaultDescription = when {
                it.productId.contains("lifetime", ignoreCase = true) -> "Пожизненное сохранение снимков в режиме внешней вспышки"
                else -> "Сохранение снимков в режиме внешней вспышки"
            }
            ProductUI(
                productId = it.productId,
                title = it.title.ifEmpty { defaultTitle },
                description = it.description.ifEmpty { defaultDescription },
                price = it.price.ifEmpty { "—" }
            )
        }

        return BillingUI(
            isActiveSubscription = status.isActive,
            activeProductId = status.productId,
            products = productList
        )
    }
}

