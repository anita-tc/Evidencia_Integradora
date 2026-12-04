package com.example.pantallas

import android.content.Intent
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), SensorEventListener {

    // Declaración de los elementos de la pantalla
    private lateinit var etCorreo: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnIngresar: Button
    private lateinit var tvCrearCuenta: TextView

    // Contenedor principal para cambiar el fondo según la luz
    private var contenedorPrincipal: View? = null

    // Objeto para trabajar con la base de datos local
    private lateinit var dbHelper: DataBaseHelper

    // Objetos para el funcionamiento de Google y Firebase
    private lateinit var auth: FirebaseAuth
    private lateinit var credentialManager: CredentialManager
    private lateinit var btnGoogle: ImageButton

    // Objetos para manejar el sensor de luz ambiental
    private var sensorManager: SensorManager? = null
    private var sensorLuz: Sensor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // Enlazar el contenedor raíz y el texto para crear una cuenta
        contenedorPrincipal = findViewById(R.id.main)
        tvCrearCuenta = findViewById(R.id.tvCrearCuenta)

        // Enlazar los campos de texto y botones
        etCorreo = findViewById(R.id.etCorreo)
        etPassword = findViewById(R.id.etPass)
        btnIngresar = findViewById(R.id.btnIngresar)
        btnGoogle = findViewById(R.id.btnGoogle)

        // Inicializar la conexión con la base de datos local
        dbHelper = DataBaseHelper(this)

        // Inicializar Firebase Auth y Credential Manager
        auth = FirebaseAuth.getInstance()
        credentialManager = CredentialManager.create(this)

        // Inicializar el administrador de sensores y obtener el sensor de luz
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        sensorLuz = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

        // Validar si el dispositivo cuenta con sensor de luz
        if (sensorLuz == null) {
            Toast.makeText(this, "Este dispositivo no tiene sensor de luz", Toast.LENGTH_SHORT).show()
        }

        // Evento para iniciar sesión con correo y contraseña
        btnIngresar.setOnClickListener {
            iniciarSesion()
        }

        // Evento para iniciar sesión con Google
        btnGoogle.setOnClickListener {
            iniciarSesionGoogle()
        }

        // Evento para ir a la pantalla de registro
        tvCrearCuenta.setOnClickListener {
            val intent = Intent(this, RegistroActivity::class.java)
            startActivity(intent)
        }
    }

    // Método para validar e iniciar sesión con la base de datos local
    private fun iniciarSesion() {
        val correo = etCorreo.text.toString().trim()
        val pass = etPassword.text.toString().trim()

        if (correo.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Complete todos los campos", Toast.LENGTH_SHORT).show()
            return
        }

        // Consultar credenciales en la BD local
        val resultado = dbHelper.inisiarSesion(correo, pass)

        if (resultado) {
            Toast.makeText(this, "Bienvenido", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, HomeActivity::class.java)
            startActivity(intent)
            finish()
        } else {
            Toast.makeText(this, "Credenciales incorrectas", Toast.LENGTH_SHORT).show()
        }
    }

    // Método para autenticar en Firebase con Google
    private fun autenticaFirebase(idToken: String) {
        val credencialFirebase = GoogleAuthProvider.getCredential(idToken, null)

        auth.signInWithCredential(credencialFirebase).addOnCompleteListener(this) { inicio ->
            if (inicio.isSuccessful) {
                val usuario = auth.currentUser
                Toast.makeText(this, "Bienvenido ${usuario?.displayName}", Toast.LENGTH_SHORT).show()

                val intent = Intent(this, HomeActivity::class.java)
                startActivity(intent)
                finish()
            } else {
                Toast.makeText(this, "Error al iniciar con Firebase: ${inicio.exception?.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Método para procesar la credencial obtenida de Google
    private fun procesarCredencial(credential: Credential) {
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            try {
                val credencialGoogle = GoogleIdTokenCredential.createFrom(credential.data)
                autenticaFirebase(credencialGoogle.idToken)
            } catch (e: GoogleIdTokenParsingException) {
                Toast.makeText(this, "Credencial Inválida", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Método para iniciar sesión usando Google Identity / Credential Manager
    private fun iniciarSesionGoogle() {
        val inicioGoogle = GetSignInWithGoogleOption.Builder(
            getString(R.string.default_web_client_id)
        ).build()

        val solicitud = GetCredentialRequest.Builder()
            .addCredentialOption(inicioGoogle)
            .build()

        lifecycleScope.launch {
            try {
                val resultado = credentialManager.getCredential(
                    context = this@MainActivity,
                    request = solicitud
                )
                procesarCredencial(resultado.credential)
            } catch (e: GetCredentialException) {
                Toast.makeText(this@MainActivity, "Error al iniciar", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Método para mantener la sesión abierta si el usuario ya se había logueado
    override fun onStart() {
        super.onStart()
        val usuarioActual = auth.currentUser
        if (usuarioActual != null) {
            val intent = Intent(this, HomeActivity::class.java)
            startActivity(intent)
            finish()
        }
    }

    // Se ejecuta cuando cambia el valor leído por el sensor de luz
    override fun onSensorChanged(event: SensorEvent?) {
        // Verificar que el evento provenga del sensor de luz
        if (event?.sensor?.type == Sensor.TYPE_LIGHT) {
            // Leer el nivel de iluminación en lux
            val luz = event.values[0]

            // Cambiar colores según el nivel de luz ambiental
            if (luz < 50f) {
                contenedorPrincipal?.setBackgroundColor(Color.parseColor("#121212"))
                tvCrearCuenta.setTextColor(Color.BLACK)
            } else if (luz > 500f) {
                contenedorPrincipal?.setBackgroundColor(Color.WHITE)
                tvCrearCuenta.setTextColor(Color.BLACK)
            }
        }
    }

    // Método obligatorio de SensorEventListener
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Sin cambios necesarios
    }

    // Registrar el sensor cuando la actividad vuelve a estar visible
    override fun onResume() {
        super.onResume()
        val sensorActual = sensorLuz
        if (sensorActual != null) {
            sensorManager?.registerListener(
                this,
                sensorActual,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    // Liberar el sensor cuando la actividad pasa a segundo plano
    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }
}