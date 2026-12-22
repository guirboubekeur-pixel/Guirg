package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoreholeRecord
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoreholeEditorSheet(
    initialRecord: BoreholeRecord,
    isNewRecord: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (BoreholeRecord) -> Unit,
    onDelete: (() -> Unit)? = null,
    onCopyText: (String) -> Unit = {},
    onShareText: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialRecord) { mutableStateOf(initialRecord) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Sheet Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isNewRecord) "إضافة منقب جديد" else draft.displayTitle(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!isNewRecord) {
                    Row {
                        IconButton(
                            onClick = { onShareText(draft.formatAsTextSummary()) },
                            modifier = Modifier.testTag("sheet_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.action_share)
                            )
                        }
                        if (onDelete != null) {
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.testTag("sheet_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionLabel("الهوية والموقع")
                EditorField(
                    label = stringResource(R.string.field_well_name),
                    value = draft.wellName,
                    onValueChange = { draft = draft.copy(wellName = it) },
                    testTag = "input_well_name"
                )
                EditorField(
                    label = stringResource(R.string.field_owner_name),
                    value = draft.ownerName,
                    onValueChange = { draft = draft.copy(ownerName = it) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorField(
                        label = stringResource(R.string.field_permit_number),
                        value = draft.permitNumber,
                        onValueChange = { draft = draft.copy(permitNumber = it) },
                        modifier = Modifier.weight(1f)
                    )
                    EditorField(
                        label = stringResource(R.string.field_status),
                        value = draft.status,
                        onValueChange = { draft = draft.copy(status = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                EditorField(
                    label = stringResource(R.string.field_location_name),
                    value = draft.locationName,
                    onValueChange = { draft = draft.copy(locationName = it) }
                )

                Spacer(modifier = Modifier.height(4.dp))
                SectionLabel("الإحداثيات الجغرافية")
                EditorField(
                    label = stringResource(R.string.field_well_coords),
                    value = draft.wellCoordinates,
                    onValueChange = { draft = draft.copy(wellCoordinates = it) },
                    isMonospace = true,
                    trailingIcon = {
                        if (draft.wellCoordinates.isNotBlank()) {
                            IconButton(onClick = { onCopyText(draft.wellCoordinates) }) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    testTag = "input_well_coords"
                )
                EditorField(
                    label = stringResource(R.string.field_coord_system),
                    value = draft.wellCoordSystem,
                    onValueChange = { draft = draft.copy(wellCoordSystem = it) },
                    isMonospace = true
                )
                EditorField(
                    label = stringResource(R.string.field_land_coords),
                    value = draft.landCoordinates,
                    onValueChange = { draft = draft.copy(landCoordinates = it) },
                    isMonospace = true,
                    minLines = 2,
                    trailingIcon = {
                        if (draft.landCoordinates.isNotBlank()) {
                            IconButton(onClick = { onCopyText(draft.landCoordinates) }) {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = stringResource(R.string.action_copy),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))
                SectionLabel("القياسات الهيدروليكية والمساحة")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorField(
                        label = stringResource(R.string.field_depth),
                        value = draft.depth,
                        onValueChange = { draft = draft.copy(depth = it) },
                        modifier = Modifier.weight(1f),
                        testTag = "input_depth"
                    )
                    EditorField(
                        label = stringResource(R.string.field_flow_rate),
                        value = draft.flowRate,
                        onValueChange = { draft = draft.copy(flowRate = it) },
                        modifier = Modifier.weight(1f),
                        testTag = "input_flow_rate"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorField(
                        label = stringResource(R.string.field_area),
                        value = draft.area,
                        onValueChange = { draft = draft.copy(area = it) },
                        modifier = Modifier.weight(1f),
                        testTag = "input_area"
                    )
                    EditorField(
                        label = stringResource(R.string.field_water_level),
                        value = draft.waterLevel,
                        onValueChange = { draft = draft.copy(waterLevel = it) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                SectionLabel("التفاصيل التقنية والملاحظات")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorField(
                        label = stringResource(R.string.field_casing_diameter),
                        value = draft.casingDiameter,
                        onValueChange = { draft = draft.copy(casingDiameter = it) },
                        modifier = Modifier.weight(1f)
                    )
                    EditorField(
                        label = stringResource(R.string.field_drilling_date),
                        value = draft.drillingDate,
                        onValueChange = { draft = draft.copy(drillingDate = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                EditorField(
                    label = stringResource(R.string.field_pump_details),
                    value = draft.pumpDetails,
                    onValueChange = { draft = draft.copy(pumpDetails = it) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorField(
                        label = stringResource(R.string.field_water_use),
                        value = draft.waterUse,
                        onValueChange = { draft = draft.copy(waterUse = it) },
                        modifier = Modifier.weight(1f)
                    )
                    EditorField(
                        label = stringResource(R.string.field_aquifer_type),
                        value = draft.aquiferType,
                        onValueChange = { draft = draft.copy(aquiferType = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                EditorField(
                    label = stringResource(R.string.field_extra_details),
                    value = draft.extraDetails,
                    onValueChange = { draft = draft.copy(extraDetails = it) },
                    minLines = 3
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Action Bar
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onSave(draft.sanitized()) },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .height(50.dp)
                        .testTag("sheet_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isNewRecord) stringResource(R.string.action_save)
                        else stringResource(R.string.action_save_changes)
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun EditorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isMonospace: Boolean = false,
    minLines: Int = 1,
    trailingIcon: (@Composable () -> Unit)? = null,
    testTag: String? = null
) {
    val fieldModifier = modifier
        .fillMaxWidth()
        .let { if (testTag != null) it.testTag(testTag) else it }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        singleLine = minLines == 1,
        minLines = minLines,
        maxLines = if (minLines == 1) 2 else 6,
        shape = RoundedCornerShape(12.dp),
        textStyle = if (isMonospace) {
            TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                color = MaterialTheme.colorScheme.onSurface
            )
        } else {
            MaterialTheme.typography.bodyMedium
        },
        trailingIcon = trailingIcon,
        modifier = fieldModifier
    )
}
