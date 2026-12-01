package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.GradeCatalog
import com.example.model.TimetableSlot
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.ClassGradeSelectorBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox

@Composable
fun TimetableScreen(
    activeRole: UserRole,
    currentUserId: String,
    selectedGrade: Int,
    selectedDivision: String,
    isBusy: Boolean,
    timetableState: UiState<List<TimetableSlot>>,
    onGradeSelected: (Int) -> Unit,
    onDivisionSelected: (String) -> Unit,
    onSaveSlot: (
        existingId: String?,
        grade: Int,
        division: String,
        dayOfWeek: Int,
        periodNumber: Int,
        timeSlot: String,
        subject: String,
        room: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteSlot: (String) -> Unit
) {
    var selectedDay by remember { mutableIntStateOf(1) }
    var onlyMine by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<TimetableSlot?>(null) }
    var showSlotDialog by remember { mutableStateOf(false) }

    val canEdit = activeRole != UserRole.PARENT

    Scaffold(
        floatingActionButton = {
            if (canEdit) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingSlot = null
                        showSlotDialog = true
                    },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("तासिका जोडा") },
                    modifier = Modifier.testTag("add_timetable_fab")
                )
            }
        }
    ) { innerPadding ->
        when (timetableState) {
            is UiState.Loading -> LoadingStateBox("वेळापत्रक लोड होत आहे...")
            is UiState.Error -> ErrorStateCard(timetableState.message)
            is UiState.Success -> {
                val classKey = GradeCatalog.classKey(selectedGrade, selectedDivision)
                val filteredSlots = timetableState.data.filter { slot ->
                    val matchesDay = slot.dayOfWeek == selectedDay
                    val matchesScope = if (onlyMine) {
                        slot.teacherUid == currentUserId
                    } else {
                        slot.classKey == classKey
                    }
                    matchesDay && matchesScope
                }.sortedBy { it.periodNumber }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 90.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "शाळा वेळापत्रक व्यवस्थापन",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (canEdit) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = !onlyMine,
                                            onClick = { onlyMine = false },
                                            label = { Text("वर्ग वेळापत्रक") },
                                            modifier = Modifier.testTag("filter_class_timetable")
                                        )
                                        FilterChip(
                                            selected = onlyMine,
                                            onClick = { onlyMine = true },
                                            label = { Text("माझे वैयक्तिक वेळापत्रक") },
                                            modifier = Modifier.testTag("filter_my_timetable")
                                        )
                                    }
                                }
                                if (!onlyMine) {
                                    ClassGradeSelectorBar(
                                        selectedGrade = selectedGrade,
                                        selectedDivision = selectedDivision,
                                        onGradeSelected = onGradeSelected,
                                        onDivisionSelected = onDivisionSelected
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GradeCatalog.daysOfWeek.forEach { (dayNum, dayName) ->
                                        FilterChip(
                                            selected = dayNum == selectedDay,
                                            onClick = { selectedDay = dayNum },
                                            label = { Text(dayName) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                            ),
                                            modifier = Modifier.testTag("day_chip_$dayNum")
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredSlots.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = "${GradeCatalog.dayLabel(selectedDay)} साठी तासिका उपलब्ध नाहीत",
                                    subtitle = if (canEdit) {
                                        "शिक्षक स्वतःच्या वेळापत्रकाची नोंद 'तासिका जोडा' बटणावरून करू शकतात."
                                    } else {
                                        "या दिवशी अद्याप तासिका नोंदवलेल्या नाहीत."
                                    },
                                    icon = Icons.Rounded.CalendarMonth,
                                    actionLabel = if (canEdit) "तासिका जोडा" else null,
                                    onAction = if (canEdit) {
                                        {
                                            editingSlot = null
                                            showSlotDialog = true
                                        }
                                    } else null
                                )
                            }
                        } else {
                            items(filteredSlots, key = { it.id }) { slot ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("timetable_slot_${slot.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(52.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "तास ${GradeCatalog.toMarathiNumber(slot.periodNumber)}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = slot.subject,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${GradeCatalog.classDisplay(slot.grade, slot.division)} • शिक्षक: ${slot.teacherName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Schedule,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = if (slot.room.isNotBlank()) "${slot.timeSlot} • ${slot.room}" else slot.timeSlot,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (canEdit && (slot.teacherUid == currentUserId || activeRole == UserRole.ADMIN)) {
                                            IconButton(
                                                onClick = {
                                                    editingSlot = slot
                                                    showSlotDialog = true
                                                },
                                                modifier = Modifier.testTag("edit_slot_${slot.id}")
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "संपादित करा")
                                            }
                                            IconButton(
                                                onClick = { onDeleteSlot(slot.id) },
                                                modifier = Modifier.testTag("delete_slot_${slot.id}")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Delete,
                                                    contentDescription = "हटवा",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSlotDialog) {
        TimetableSlotDialog(
            initialSlot = editingSlot,
            defaultGrade = selectedGrade,
            defaultDivision = selectedDivision,
            defaultDay = selectedDay,
            isBusy = isBusy,
            onDismiss = { showSlotDialog = false },
            onSave = { grade, div, day, period, time, subject, room ->
                onSaveSlot(editingSlot?.id, grade, div, day, period, time, subject, room) {
                    showSlotDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimetableSlotDialog(
    initialSlot: TimetableSlot?,
    defaultGrade: Int,
    defaultDivision: String,
    defaultDay: Int,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        grade: Int,
        division: String,
        dayOfWeek: Int,
        periodNumber: Int,
        timeSlot: String,
        subject: String,
        room: String
    ) -> Unit
) {
    var grade by remember { mutableIntStateOf(initialSlot?.grade ?: defaultGrade) }
    var division by remember { mutableStateOf(initialSlot?.division ?: defaultDivision) }
    var dayOfWeek by remember { mutableIntStateOf(initialSlot?.dayOfWeek ?: defaultDay) }
    var periodNumber by remember { mutableIntStateOf(initialSlot?.periodNumber ?: 1) }
    var timeSlot by remember {
        mutableStateOf(
            initialSlot?.timeSlot ?: GradeCatalog.defaultTimeSlots.getOrElse(0) { "०९:०० - ०९:४५" }
        )
    }
    var subject by remember { mutableStateOf(initialSlot?.subject ?: GradeCatalog.subjects.first()) }
    var room by remember { mutableStateOf(initialSlot?.room ?: "खोली १०१") }
    var subjectExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSlot == null) "नवीन तासिका जोडा" else "तासिका संपादित करा") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("इयत्ता व तुकडी", style = MaterialTheme.typography.labelLarge)
                ClassGradeSelectorBar(
                    selectedGrade = grade,
                    selectedDivision = division,
                    onGradeSelected = { grade = it },
                    onDivisionSelected = { division = it }
                )

                Text("वार निवडा", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GradeCatalog.daysOfWeek.forEach { (dNum, dLabel) ->
                        FilterChip(
                            selected = dayOfWeek == dNum,
                            onClick = { dayOfWeek = dNum },
                            label = { Text(dLabel) }
                        )
                    }
                }

                Text("तासिका क्रमांक", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..8).forEach { p ->
                        FilterChip(
                            selected = periodNumber == p,
                            onClick = {
                                periodNumber = p
                                timeSlot = GradeCatalog.defaultTimeSlots.getOrElse(p - 1) { timeSlot }
                            },
                            label = { Text(GradeCatalog.toMarathiNumber(p)) }
                        )
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = subjectExpanded,
                    onExpandedChange = { subjectExpanded = !subjectExpanded }
                ) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("विषय") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("slot_subject_input")
                    )
                    ExposedDropdownMenu(
                        expanded = subjectExpanded,
                        onDismissRequest = { subjectExpanded = false }
                    ) {
                        GradeCatalog.subjects.forEach { subj ->
                            DropdownMenuItem(
                                text = { Text(subj) },
                                onClick = {
                                    subject = subj
                                    subjectExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = timeSlot,
                    onValueChange = { timeSlot = it },
                    label = { Text("वेळ (उदा. ०९:०० - ०९:४५)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slot_time_input")
                )

                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("वर्ग खोली") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slot_room_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(grade, division, dayOfWeek, periodNumber, timeSlot, subject, room) },
                enabled = !isBusy && subject.isNotBlank() && timeSlot.isNotBlank(),
                modifier = Modifier.testTag("save_timetable_slot_button")
            ) {
                Text("जतन करा")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("रद्द करा")
            }
        }
    )
}
