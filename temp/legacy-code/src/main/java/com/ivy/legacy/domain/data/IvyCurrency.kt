package com.ivy.wallet.domain.data

import android.icu.util.Currency
import androidx.compose.runtime.Immutable
import com.ivy.legacy.utils.getDefaultFIATCurrency

@Immutable
data class IvyCurrency(
    val code: String,
    val name: String,
) {
    companion object {
        private const val FIAT_DECIMAL = 2

        fun getAvailable(): List<IvyCurrency> {
            return Currency.getAvailableCurrencies()
                .map {
                    IvyCurrency(
                        code = it.currencyCode,
                        name = it.displayName,
                    )
                }
        }

        fun fromCode(code: String): IvyCurrency? {
            if (code.isBlank()) return null

            return try {
                val fiat = Currency.getInstance(code)
                IvyCurrency(
                    fiatCurrency = fiat
                )
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }

        fun getDefault(): IvyCurrency = IvyCurrency(
            fiatCurrency = getDefaultFIATCurrency()
        )

        @Suppress("UNUSED_PARAMETER")
        fun getDecimalPlaces(assetCode: String): Int = FIAT_DECIMAL
    }

    constructor(fiatCurrency: Currency) : this(
        code = fiatCurrency.currencyCode,
        name = fiatCurrency.displayName,
    )
}
