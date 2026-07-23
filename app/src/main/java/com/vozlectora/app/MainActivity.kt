package com.vozlectora.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PantallaPrincipal(viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaPrincipal(viewModel: MainViewModel) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var expandido by remember { mutableStateOf(false) }
    var mostrarDialogoImportar by remember { mutableStateOf(false) }
    var uriPendiente by remember { mutableStateOf<Uri?>(null) }

    val selectorZip = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uriPendiente = uri
        if (uri != null) mostrarDialogoImportar = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("VozLectora", style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = estado.texto,
            onValueChange = viewModel::actualizarTexto,
            label = { Text("Pega aquí tu texto") },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default)
        )

        ExposedDropdownMenuBox(expanded = expandido, onExpandedChange = { expandido = it }) {
            OutlinedTextField(
                value = "${estado.vozSeleccionada.displayName} (${estado.vozSeleccionada.language})",
                onValueChange = {},
                readOnly = true,
                label = { Text("Voz") },
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(expanded = expandido, onDismissRequest = { expandido = false }) {
                estado.voces.forEach { voz ->
                    DropdownMenuItem(
                        text = {
                            val genero = if (voz.gender == Gender.MASCULINO) "hombre" else "mujer"
                            Text("${voz.displayName} · ${voz.language} · $genero")
                        },
                        onClick = {
                            viewModel.seleccionarVoz(voz)
                            expandido = false
                        }
                    )
                }
            }
        }

        if (estado.descargando) {
            Column {
                Text("Descargando voz… ${estado.progresoDescarga}%")
                LinearProgressIndicator(
                    progress = { estado.progresoDescarga / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (estado.reproduciendo) viewModel.detener() else viewModel.reproducir() },
                enabled = estado.texto.isNotBlank() && !estado.exportando
            ) {
                Icon(if (estado.reproduciendo) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (estado.reproduciendo) "Detener" else "Reproducir")
            }

            Button(
                onClick = { viewModel.exportarMp3("voz_${System.currentTimeMillis()}.mp3") },
                enabled = estado.texto.isNotBlank() && !estado.exportando && !estado.reproduciendo
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (estado.exportando) "Guardando…" else "Guardar MP3")
            }
        }

        OutlinedButton(onClick = { selectorZip.launch(arrayOf("application/zip")) }) {
            Icon(Icons.Filled.Upload, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Importar voz (.zip)")
        }

        estado.mensaje?.let { mensaje ->
            Text(mensaje, color = MaterialTheme.colorScheme.primary)
        }
    }

    if (mostrarDialogoImportar && uriPendiente != null) {
        DialogoImportarVoz(
            onConfirmar = { nombre, genero ->
                viewModel.importarVoz(uriPendiente!!, nombre, genero)
                mostrarDialogoImportar = false
            },
            onCancelar = { mostrarDialogoImportar = false }
        )
    }
}

@Composable
fun DialogoImportarVoz(onConfirmar: (String, Gender) -> Unit, onCancelar: () -> Unit) {
    var nombre by remember { mutableStateOf("") }
    var genero by remember { mutableStateOf(Gender.MASCULINO) }

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Importar voz") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre para esta voz") }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = genero == Gender.MASCULINO, onClick = { genero = Gender.MASCULINO })
                    Text("Hombre")
                    Spacer(Modifier.width(12.dp))
                    RadioButton(selected = genero == Gender.FEMENINO, onClick = { genero = Gender.FEMENINO })
                    Text("Mujer")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (nombre.isNotBlank()) onConfirmar(nombre, genero) }) { Text("Importar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        }
    )
}
