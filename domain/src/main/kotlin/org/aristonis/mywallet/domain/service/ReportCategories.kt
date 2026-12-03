package org.aristonis.mywallet.domain.service

import org.aristonis.mywallet.domain.model.Category
import org.aristonis.mywallet.domain.model.CategoryTotal
import org.aristonis.mywallet.domain.model.Money
import org.aristonis.mywallet.domain.model.ReportCategory
import org.aristonis.mywallet.domain.model.ReportSubCategory
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Turns Tracking's category totals into report rows with names and shares.
 *
 * A share is the category total over the total of its side, as a percentage rounded HALF_UP to one
 * decimal for each category on its own. The rounded shares are not forced to add up to 100: three
 * equal categories each show 33.3, which is what each one is, rather than a made-up 33.4.
 */
object ReportCategories {
    private const val PERCENT = 100
    private const val SHARE_DECIMALS = 1

    fun build(totals: List<CategoryTotal>, byId: Map<Long, Category>, side: Money): List<ReportCategory> =
        totals.map { total ->
            ReportCategory(
                categoryId = total.categoryId,
                category = byId[total.categoryId],
                total = total.total,
                share = shareOf(total.total, side),
                subCategories = total.subCategories.map { sub ->
                    ReportSubCategory(sub.subCategoryId, sub.subCategoryId?.let(byId::get), sub.total)
                },
            )
        }

    /** The share of [total] in [side] as a percentage, or null when [side] is not above zero. */
    fun shareOf(total: Money, side: Money): BigDecimal? {
        if (!side.isPositive) return null
        return total.amount.multiply(BigDecimal(PERCENT))
            .divide(side.amount, SHARE_DECIMALS, RoundingMode.HALF_UP)
    }
}
