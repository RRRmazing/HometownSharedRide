package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import cn.hometown.ride.data.displayPlace

data class PassengerStops(val pickup: String = "", val dropoff: String = "")

/** Exact stops already returned for the signed-in passenger's own demands. */
fun passengerStops(state: RideState, occurrenceId: Int): PassengerStops {
    val user = state.user?.takeIf { it.isPassenger } ?: return PassengerStops()
    val demand = (state.myDemands + state.pastDemands).firstOrNull {
        it.id == occurrenceId && it.owner_id == user.id
    }
    return PassengerStops(demand?.pickup.orEmpty(), demand?.dropoff.orEmpty())
}

@Composable fun PassengerPlaces(stops: PassengerStops, compact: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
        PassengerPlace("上车点", stops.pickup, Success, compact)
        PassengerPlace("下车点", stops.dropoff, Brand, compact)
    }
}

@Composable private fun PassengerPlace(label: String, value: String, dot: Color, compact: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RideSpace.small), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(RideSpace.small).background(dot, CircleShape).semantics { contentDescription = label })
        Text(displayPlace(value).replace('\n', ' ').ifBlank { "尚未填写具体${label}" },
            modifier = Modifier.weight(1f),
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = if (value.isBlank()) TextSecondary else TextPrimary)
    }
}
