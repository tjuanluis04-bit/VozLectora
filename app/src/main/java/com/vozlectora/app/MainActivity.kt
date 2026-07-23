package com.vozlectora.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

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
    var mostrarDialogoPausas by remember { mutableStateOf(false) }
    var uriPendiente by remember { mutableStateOf<Uri?>(null) }

    val selectorZip = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uriPendiente = uri
        if (uri != null) mostrarDialogoImportar = true
    }

    // En Android 9 o anterior hace falta el permiso en tiempo de ejecución
    // para poder guardar el mp3 en Música/VozLectora.
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val solicitarPermiso = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) viewModel.exportarMp3("voz_${System.currentTimeMillis()}.mp3")
    }

    fun exportarConPermiso() {
        val necesitaPermiso = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (necesitaPermiso) {
            solicitarPermiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.exportarMp3("voz_${System.currentTimeMillis()}.mp3")
        }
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

        Column {
            Text("Velocidad: ${String.format("%.2fx", estado.velocidad)}")
            Slider(
                value = estado.velocidad,
                onValueChange = { viewModel.actualizarVelocidad(it) },
                valueRange = 0.5f..2.0f,
                steps = 14,
            )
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
                onClick = { exportarConPermiso() },
                enabled = estado.texto.isNotBlank() && !estado.exportando && !estado.reproduciendo
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (estado.exportando) "Guardando…" else "Guardar MP3")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { selectorZip.launch(arrayOf("application/zip")) }) {
                Icon(Icons.Filled.Upload, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Importar voz")
            }
            OutlinedButton(onClick = { mostrarDialogoPausas = true }) {
                Icon(Icons.Filled.Settings, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Pausas")
            }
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

    if (mostrarDialogoPausas) {
        DialogoPausas(
            configActual = estado.pausas,
            onConfirmar = {
                viewModel.actualizarPausas(it)
                mostrarDialogoPausas = false
            },
            onCancelar = { mostrarDialogoPausas = false }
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

@Composable
fun DialogoPausas(
    configActual: TextChunker.ConfigPausas,
    onConfirmar: (TextChunker.ConfigPausas) -> Unit,
    onCancelar: () -> Unit,
) {
    var punto by remember { mutableStateOf(configActual.punto.toFloat()) }
    var coma by remember { mutableStateOf(configActual.coma.toFloat()) }
    var puntoYComa by remember { mutableStateOf(configActual.puntoYComa.toFloat()) }
    var dosPuntos by remember { mutableStateOf(configActual.dosPuntos.toFloat()) }
    var comillas by remember { mutableStateOf(configActual.comillas.toFloat()) }
    var saltoDeLinea by remember { mutableStateOf(configActual.saltoDeLinea.toFloat()) }

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Duración de pausas") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ControlPausa("Punto ( . ! ? )", punto) { punto = it }
                ControlPausa("Coma ( , )", coma) { coma = it }
                ControlPausa("Punto y coma ( ; )", puntoYComa) { puntoYComa = it }
                ControlPausa("Dos puntos ( : )", dosPuntos) { dosPuntos = it }
                ControlPausa("Comillas ( \" )", comillas) { comillas = it }
                ControlPausa("Salto de línea", saltoDeLinea) { saltoDeLinea = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirmar(
                    TextChunker.ConfigPausas(
                        punto = punto.roundToInt(),
                        coma = coma.roundToInt(),
                        puntoYComa = puntoYComa.roundToInt(),
                        dosPuntos = dosPuntos.roundToInt(),
                        comillas = comillas.roundToInt(),
                        saltoDeLinea = saltoDeLinea.roundToInt(),
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        }
    )
}

@Composable
private fun ControlPausa(etiqueta: String, valor: Float, onCambio: (Float) -> Unit) {
    Column {
        Text("$etiqueta: ${valor.roundToInt()} ms")
        Slider(value = valor, onValueChange = onCambio, valueRange = 0f..1500f)
    }
}
