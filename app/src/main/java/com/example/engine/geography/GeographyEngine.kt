package com.example.engine.geography

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import com.example.core.model.GeoStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class UsStateInfo(
    val code: String,
    val name: String,
    val commonlyRestrictedNote: String? = null
)

object GeographyEngine {

    val US_STATES: List<UsStateInfo> = listOf(
        UsStateInfo("AL", "Alabama"),
        UsStateInfo("AK", "Alaska"),
        UsStateInfo("AZ", "Arizona"),
        UsStateInfo("AR", "Arkansas"),
        UsStateInfo("CA", "California"),
        UsStateInfo("CO", "Colorado"),
        UsStateInfo("CT", "Connecticut"),
        UsStateInfo("DE", "Delaware"),
        UsStateInfo("DC", "District of Columbia"),
        UsStateInfo("FL", "Florida", "Frequently caps single-prize sweepstakes redemption at $5,000."),
        UsStateInfo("GA", "Georgia"),
        UsStateInfo("HI", "Hawaii"),
        UsStateInfo("ID", "Idaho", "Frequently restricted by sweepstakes operators."),
        UsStateInfo("IL", "Illinois"),
        UsStateInfo("IN", "Indiana"),
        UsStateInfo("IA", "Iowa"),
        UsStateInfo("KS", "Kansas"),
        UsStateInfo("KY", "Kentucky", "Frequently subject to operator-specific restrictions."),
        UsStateInfo("LA", "Louisiana"),
        UsStateInfo("ME", "Maine"),
        UsStateInfo("MD", "Maryland"),
        UsStateInfo("MA", "Massachusetts"),
        UsStateInfo("MI", "Michigan", "Frequently restricted for sweepstakes casino platforms."),
        UsStateInfo("MN", "Minnesota"),
        UsStateInfo("MS", "Mississippi"),
        UsStateInfo("MO", "Missouri"),
        UsStateInfo("MT", "Montana"),
        UsStateInfo("NE", "Nebraska"),
        UsStateInfo("NV", "Nevada", "Frequently restricted by sweepstakes operators."),
        UsStateInfo("NH", "New Hampshire"),
        UsStateInfo("NJ", "New Jersey"),
        UsStateInfo("NM", "New Mexico"),
        UsStateInfo("NY", "New York", "Frequently caps single-prize sweepstakes redemption at $5,000."),
        UsStateInfo("NC", "North Carolina"),
        UsStateInfo("ND", "North Dakota"),
        UsStateInfo("OH", "Ohio"),
        UsStateInfo("OK", "Oklahoma"),
        UsStateInfo("OR", "Oregon"),
        UsStateInfo("PA", "Pennsylvania"),
        UsStateInfo("RI", "Rhode Island"),
        UsStateInfo("SC", "South Carolina"),
        UsStateInfo("SD", "South Dakota"),
        UsStateInfo("TN", "Tennessee"),
        UsStateInfo("TX", "Texas"),
        UsStateInfo("UT", "Utah"),
        UsStateInfo("VT", "Vermont"),
        UsStateInfo("VA", "Virginia"),
        UsStateInfo("WA", "Washington", "Commonly prohibited for real-money sweepstakes & social slot redemptions."),
        UsStateInfo("WV", "West Virginia"),
        UsStateInfo("WI", "Wisconsin"),
        UsStateInfo("WY", "Wyoming")
    )

    private val stateByName = US_STATES.associateBy { it.name.lowercase(Locale.US) }
    private val stateByCode = US_STATES.associateBy { it.code.uppercase(Locale.US) }

    fun findState(codeOrName: String): UsStateInfo? {
        val clean = codeOrName.trim()
        return stateByCode[clean.uppercase(Locale.US)] ?: stateByName[clean.lowercase(Locale.US)]
    }

    /**
     * Scans public terms text for explicit state exclusion lists such as
     * "excluding Washington, Idaho, Michigan, and Nevada".
     */
    fun detectRestrictedStatesFromText(termsText: String): Set<String> {
        val found = mutableSetOf<String>()
        val clauses = Regex(
            "(?i)(?:excluding|except|void in|not available in|restricted in|residents of|prohibited in)([^.]{1,280})"
        ).findAll(termsText)

        for (match in clauses) {
            val snippet = match.groupValues[1]
            for (state in US_STATES) {
                val nameRegex = Regex("(?i)\\b${Regex.escape(state.name)}\\b")
                val codeRegex = Regex("\\b${state.code}\\b")
                if (nameRegex.containsMatchIn(snippet) || (state.code != "IN" && state.code != "OR" && state.code != "ME" && codeRegex.containsMatchIn(snippet))) {
                    found.add(state.code)
                }
            }
        }
        return found
    }

    fun evaluateStateStatus(
        explicitRestrictedCodes: Set<String>,
        targetStateCode: String,
        hasTermsSource: Boolean
    ): GeoStatus {
        val code = targetStateCode.uppercase(Locale.US)
        if (!hasTermsSource) return GeoStatus.UNKNOWN
        if (code in explicitRestrictedCodes) return GeoStatus.RESTRICTED
        val info = stateByCode[code]
        if (info?.commonlyRestrictedNote != null && explicitRestrictedCodes.isEmpty()) {
            return GeoStatus.UNCERTAIN
        }
        return GeoStatus.PERMITTED
    }

    /**
     * Resolves the user's state from Android's standard LocationManager when
     * ACCESS_COARSE_LOCATION has already been granted by the user. Never spoofs location.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    suspend fun detectStateCodeFromCoarseLocation(context: Context): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    ?: return@runCatching null
                val location = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                    ?: return@runCatching null
                val geocoder = Geocoder(context, Locale.US)
                val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)
                } else {
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)
                }
                val adminArea = addresses?.firstOrNull()?.adminArea ?: return@runCatching null
                findState(adminArea)?.code
            }.getOrNull()
        }
}
