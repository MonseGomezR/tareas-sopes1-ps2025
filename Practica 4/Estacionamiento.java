import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

/**
 * Ejercicio 1: Estacionamiento Inteligente
 *
 * Descripción:
 * Simula un estacionamiento de 20 espacios con zona VIP de 5 espacios.
 * Maneja dos tipos de vehículos: Carros (1 espacio) y Camiones (2 espacios).
 * Máximo 3 camiones simultáneos dentro del recinto.
 * Los vehículos tienen tiempo máximo de espera antes de desistir.
 *
 * Semáforos utilizados:
 * - espaciosGenerales: controla la capacidad total del estacionamiento (20 permisos)
 * - zonaCamiones: limita a máximo 3 camiones simultáneos (3 permisos)
 * - logMutex: exclusión mutua para escritura en archivo de log
 */
public class Estacionamiento {

    // ─── Configuración del estacionamiento ───────────────────────────────────
    static final int CAPACIDAD_TOTAL = 20;
    static final int ZONA_VIP = 5;
    static final int MAX_CAMIONES = 3;
    static final int NUM_CARROS = 50;
    static final int NUM_CAMIONES = 10;
    static final long TIMEOUT_ESPERA = 5000; // ms máximos de espera

    // ─── Semáforos ───────────────────────────────────────────────────────────
    /**
     * Semáforo de conteo (counting semaphore) con 15 permisos.
     * Representa los espacios generales (20 - 5 VIP = 15).
     * Los carros pueden usar estos 15 + los 5 VIP si están libres.
     * Los camiones sólo pueden usar estos 15 (necesitan 2 permisos cada uno).
     */
    static final Semaphore espaciosGenerales = new Semaphore(CAPACIDAD_TOTAL - ZONA_VIP, true);

    /**
     * Semáforo de conteo con 5 permisos para la zona VIP.
     * Solo los carros pueden adquirir permisos de esta zona.
     */
    static final Semaphore espaciosVIP = new Semaphore(ZONA_VIP, true);

    // Semáforo de conteo con 3 permisos para limitar camiones simultáneos.
    static final Semaphore zonaCamiones = new Semaphore(MAX_CAMIONES, true);

    // Mutex (semáforo binario) para sincronizar escritura en el log.
    static final Semaphore logMutex = new Semaphore(1, true);

    // ─── Contadores atómicos (thread-safe) ───────────────────────────────────
    static final AtomicInteger carrosDentro = new AtomicInteger(0);
    static final AtomicInteger camionesDentro = new AtomicInteger(0);
    static final AtomicInteger vehiculosEspera = new AtomicInteger(0);
    static final AtomicInteger desistimientos = new AtomicInteger(0);

    // ─── Logger ──────────────────────────────────────────────────────────────
    static PrintWriter logWriter;
    static final DateTimeFormatter fmt =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    public static void main(String[] args) throws Exception {
        // Inicializar archivo de log
        logWriter = new PrintWriter(new FileWriter("estacionamiento.log"), true);
        escribirLog("=".repeat(80));
        escribirLog("  SISTEMA DE ESTACIONAMIENTO INTELIGENTE - INICIO DE OPERACIONES");
        escribirLog("  Capacidad total: " + CAPACIDAD_TOTAL +
                    " | Zona VIP: " + ZONA_VIP +
                    " | Max camiones: " + MAX_CAMIONES);
        escribirLog("=".repeat(80));

        List<Thread> hilos = new ArrayList<>();

        // Crear hilos de carros
        for (int i = 1; i <= NUM_CARROS; i++) {
            final int id = i;
            Thread t = new Thread(() -> manejarCarro(id));
            t.setName("Carro-" + id);
            hilos.add(t);
        }

        // Crear hilos de camiones
        for (int i = 1; i <= NUM_CAMIONES; i++) {
            final int id = i;
            Thread t = new Thread(() -> manejarCamion(id));
            t.setName("Camion-" + id);
            hilos.add(t);
        }

        // Mezclar para simular llegadas aleatorias
        Collections.shuffle(hilos);

        // Arrancar todos los hilos con pequeño retraso entre llegadas
        Random rnd = new Random();
        for (Thread t : hilos) {
            t.start();
            Thread.sleep(rnd.nextInt(200) + 50); // llegadas escalonadas
        }

        // Esperar que todos terminen
        for (Thread t : hilos) t.join();

        // Resumen final
        escribirLog("=".repeat(80));
        escribirLog("  FIN DE OPERACIONES");
        escribirLog("  Total desistimientos: " + desistimientos.get());
        escribirLog("=".repeat(80));
        logWriter.close();

        System.out.println("\n> Simulación completada. Revisa 'estacionamiento.log'");
        System.out.println("  Desistimientos totales: " + desistimientos.get());
    }

    // Lógica de CARRO
    static void manejarCarro(int id) {
        String nombre = "Carro-" + id;
        vehiculosEspera.incrementAndGet();
        log(nombre, "ESPERA", "Aguardando espacio disponible...");

        // Intenta primero espacios generales, luego VIP si no hay
        boolean usaVIP = false;
        boolean entro = false;

        try {
            // Intenta espacio general con timeout
            boolean generalOk = espaciosGenerales.tryAcquire(TIMEOUT_ESPERA, TimeUnit.MILLISECONDS);

            if (!generalOk) {
                // Intentar zona VIP
                boolean vipOk = espaciosVIP.tryAcquire(TIMEOUT_ESPERA, TimeUnit.MILLISECONDS);
                if (!vipOk) {
                    // Desiste
                    vehiculosEspera.decrementAndGet();
                    desistimientos.incrementAndGet();
                    log(nombre, "DESISTE", "Tiempo máximo de espera agotado");
                    return;
                }
                usaVIP = true;
            }

            // El carro entró
            vehiculosEspera.decrementAndGet();
            carrosDentro.incrementAndGet();
            entro = true;
            log(nombre, "ENTRADA", usaVIP ? "Ocupa espacio VIP" : "Ocupa espacio general");

            // Permanencia aleatoria dentro del estacionamiento (1-5 segundos)
            Thread.sleep(new Random().nextInt(4000) + 1000);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (entro) {
                carrosDentro.decrementAndGet();
                if (usaVIP) {
                    espaciosVIP.release();
                } else {
                    espaciosGenerales.release();
                }
                log(nombre, "SALIDA", usaVIP ? "Libera espacio VIP" : "Libera espacio general");
            }
        }
    }

    // Lógica de CAMION
    static void manejarCamion(int id) {
        String nombre = "Camion-" + id;
        vehiculosEspera.incrementAndGet();
        log(nombre, "ESPERA", "Aguardando cupo para camión...");

        boolean entro = false;
        boolean limiteOk = false;
        boolean espacioOk = false;

        try {
            // Paso 1: obtener permiso del límite de 3 camiones simultáneos
            limiteOk = zonaCamiones.tryAcquire(TIMEOUT_ESPERA, TimeUnit.MILLISECONDS);
            if (!limiteOk) {
                vehiculosEspera.decrementAndGet();
                desistimientos.incrementAndGet();
                log(nombre, "DESISTE", "Límite de camiones alcanzado - tiempo agotado");
                return;
            }

            // Paso 2: necesita 2 espacios generales (NO puede usar VIP)
            long inicio = System.currentTimeMillis();
            long restante = TIMEOUT_ESPERA;
            while (restante > 0) {
                espacioOk = espaciosGenerales.tryAcquire(2, restante, TimeUnit.MILLISECONDS);
                if (espacioOk) break;
                restante = TIMEOUT_ESPERA - (System.currentTimeMillis() - inicio);
            }

            if (!espacioOk) {
                vehiculosEspera.decrementAndGet();
                desistimientos.incrementAndGet();
                log(nombre, "DESISTE", "No hay 2 espacios generales disponibles - tiempo agotado");
                return;
            }

            // El camión entró
            vehiculosEspera.decrementAndGet();
            camionesDentro.incrementAndGet();
            entro = true;
            log(nombre, "ENTRADA", "Ocupa 2 espacios generales");

            // Permanencia aleatoria (2-6 segundos)
            Thread.sleep(new Random().nextInt(4000) + 2000);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (entro) {
                camionesDentro.decrementAndGet();
                espaciosGenerales.release(2);
                zonaCamiones.release();
                log(nombre, "SALIDA", "Libera 2 espacios generales");
            } else {
                // Si obtuvo el límite pero no los espacios, liberar el límite
                if (limiteOk && !espacioOk) {
                    zonaCamiones.release();
                }
            }
        }
    }

    // Registro de eventos en consola y archivo
    static void log(String vehiculo, String evento, String detalle) {
        int espaciosLibresGeneral = espaciosGenerales.availablePermits();
        int espaciosLibresVIP = espaciosVIP.availablePermits();
        int totalLibres = espaciosLibresGeneral + espaciosLibresVIP;

        String linea = String.format(
            "[%s] %-10s | %-8s | Carros: %2d | Camiones: %2d | " +
            "Libres: %2d (VIP: %d) | Esperando: %2d | Desistidos: %2d | %s",
            LocalTime.now().format(fmt),
            vehiculo,
            evento,
            carrosDentro.get(),
            camionesDentro.get(),
            totalLibres,
            espaciosLibresVIP,
            vehiculosEspera.get(),
            desistimientos.get(),
            detalle
        );

        System.out.println(linea);
        escribirLog(linea);
    }

    // Escritura sincronizada al archivo de log
    static void escribirLog(String linea) {
        try {
            logMutex.acquire();
            logWriter.println(linea);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            logMutex.release();
        }
    }
}