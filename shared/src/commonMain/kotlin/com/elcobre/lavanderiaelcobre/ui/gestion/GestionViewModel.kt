package com.elcobre.lavanderiaelcobre.ui.gestion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.elcobre.lavanderiaelcobre.data.OperacionComandaException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import com.elcobre.lavanderiaelcobre.data.offline.AccionEnColaException

/**
 * Base de los ViewModels de recepción, administración y reparto: lectura con
 * [cargar] (no bloquea la pantalla) y escrituras con [operar] (una a la vez, con
 * mensaje de confirmación). Un cambio de sesión invalida todo lo que esté en vuelo
 * para que los datos de una cuenta nunca aparezcan en la siguiente.
 */
abstract class GestionViewModel(private val scopeOverride: CoroutineScope? = null) : ViewModel() {
    /** Scope usado para corrutinas; permite inyectar un `TestScope` en pruebas unitarias. */
    protected val scope: CoroutineScope get() = scopeOverride ?: viewModelScope

    /** Indica si existe al menos una lectura activa lanzada con [cargar]. */
    var cargando by mutableStateOf(false)
        private set

    /** Indica si hay una escritura en curso lanzada con [operar]; evita envíos duplicados. */
    var guardando by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        protected set
    var mensaje by mutableStateOf<String?>(null)
        protected set

    // Contador de generación: cada reinicio incrementa el valor para ignorar respuestas viejas.
    private var generacion = 0

    // Cuenta lecturas simultáneas para apagar [cargando] solo cuando terminen todas.
    private var lecturas = 0
    private var sesion: Any? = null

    /**
     * Asocia el modelo a la sesión activa. Los ViewModels sobreviven al cierre de sesión,
     * así que al entrar otra cuenta (otra instancia de sesión) se descarta todo lo anterior.
     */
    fun vincularSesion(nueva: Any) {
        if (sesion === nueva) return
        if (sesion != null) reiniciar()
        sesion = nueva
    }

    /** Lectura: muestra el progreso y, si falla, el mensaje del servidor. */
    protected fun cargar(limpiarError: Boolean = true, accion: suspend () -> Unit) {
        val inicio = generacion
        lecturas++
        cargando = true
        scope.launch {
            try {
                accion()
                if (inicio == generacion && limpiarError) error = null
            } catch (fallo: OperacionComandaException) {
                if (inicio == generacion) error = fallo.message ?: "No se pudieron cargar los datos."
            } finally {
                if (inicio == generacion) {
                    lecturas--
                    cargando = lecturas > 0
                }
            }
        }
    }

    /**
     * Observa un flujo continuo (Firebase Data Connect Real Time). Mantiene [cargando] activo
     * hasta la primera emisión o error, limpia [error] con cada dato válido y descarta emisiones
     * si [generacion] cambió al cerrar o cambiar de sesión.
     */
    protected suspend fun <T> observarStream(
        flujo: Flow<T>,
        limpiarError: Boolean = true,
        alRecibir: (T) -> Unit,
    ) {
        val inicio = generacion
        var esperando = true
        lecturas++
        cargando = true
        try {
            flujo.collect { valor ->
                if (inicio != generacion) return@collect
                alRecibir(valor)
                if (limpiarError) error = null
                if (esperando) {
                    esperando = false
                    lecturas = (lecturas - 1).coerceAtLeast(0)
                    cargando = lecturas > 0
                }
            }
        } catch (fallo: OperacionComandaException) {
            if (inicio == generacion) error = fallo.message ?: "No se pudieron cargar los datos."
        } finally {
            if (esperando && inicio == generacion) {
                lecturas = (lecturas - 1).coerceAtLeast(0)
                cargando = lecturas > 0
            }
        }
    }

    /**
     * Escritura: se ignora si ya hay otra en curso (evita dobles envíos). [alTerminar]
     * recibe `null` si salió bien o el mensaje de error, para que el formulario lo muestre.
     */
    protected fun operar(confirmacion: String?, alTerminar: (String?) -> Unit = {}, accion: suspend () -> Unit) {
        if (guardando) return
        val inicio = generacion
        guardando = true
        error = null
        scope.launch {
            try {
                accion()
                if (inicio == generacion) {
                    if (confirmacion != null) mensaje = confirmacion
                    alTerminar(null)
                }
            } catch (enCola: AccionEnColaException) {
                // Sin conexión: la acción quedó guardada en el teléfono; se informa como aviso.
                if (inicio == generacion) {
                    mensaje = enCola.message
                    alTerminar(null)
                }
            } catch (fallo: OperacionComandaException) {
                if (inicio == generacion) alTerminar(fallo.message ?: "No se pudo completar la operación.")
            } finally {
                if (inicio == generacion) guardando = false
            }
        }
    }

    /** Limpia los avisos de éxito y error visibles en la pantalla actual. */
    fun limpiarMensajes() {
        mensaje = null
        error = null
    }

    /** Descarta operaciones pendientes y el estado propio al cerrar o cambiar de sesión. */
    open fun reiniciar() {
        generacion++
        scopeOverride?.coroutineContext?.cancelChildren() ?: viewModelScope.coroutineContext.cancelChildren()
        lecturas = 0
        cargando = false
        guardando = false
        error = null
        mensaje = null
    }
}

/** Hora actual en milisegundos desde la época (atrasos de producción, periodos de reportes). */
@OptIn(kotlin.time.ExperimentalTime::class)
fun ahoraMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
