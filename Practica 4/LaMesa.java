import java.util.concurrent.*;
import java.util.Random;

/**
 * Ejercicio 2: La Mesa
 *
 * Descripción:
 * 5 estudiantes sentados en mesa circular, 5 tenedores (uno entre cada par).
 * Cada estudiante necesita el tenedor izquierdo Y el derecho para comer.
 * Cada estudiante debe comer exactamente 3 veces antes de retirarse.
 *
 * Solución al deadlock:
 * Se utiliza la estrategia del "árbitro": un semáforo que permite que
 * como máximo 4 estudiantes intenten tomar tenedores al mismo tiempo.
 * Esto garantiza que al menos uno siempre pueda completar la adquisición,
 * rompiendo el ciclo de espera circular que causa deadlock.
 *
 * Semáforos utilizados:
 * - tenedor[i]: semáforo binario (mutex) por cada tenedor (5 en total)
 * - arbitro: semáforo de conteo con 4 permisos para evitar deadlock
 * - consolaMutex: mutex para imprimir el estado de forma coherente
 */
public class LaMesa {

    static final int NUM_ESTUDIANTES = 5;
    static final int VECES_COMER = 3;

    // Semáforo binario por cada tenedor (1 = disponible, 0 = en uso)
    static final Semaphore[] tenedor = new Semaphore[NUM_ESTUDIANTES];

    /**
     * Arbitro: semáforo de conteo con N-1 = 4 permisos.
     * Permite que como máximo 4 estudiantes compitan por tenedores
     * simultáneamente, garantizando que al menos uno pueda comer.
     * Esto rompe la condición de "espera circular" del deadlock.
     */
    static final Semaphore arbitro = new Semaphore(NUM_ESTUDIANTES - 1, true);

    // Mutex para impresión ordenada en consola
    static final Semaphore consolaMutex = new Semaphore(1, true);

    // Estado legible de cada estudiante para la impresión
    static final String[] estadoEstudiante = new String[NUM_ESTUDIANTES];

    // Estado de cada tenedor: true = disponible
    static final boolean[] tenedorLibre = new boolean[NUM_ESTUDIANTES];

    static {
        for (int i = 0; i < NUM_ESTUDIANTES; i++) {
            tenedor[i] = new Semaphore(1, true); // binario
            estadoEstudiante[i] = "ESTUDIANDO";
            tenedorLibre[i] = true;
        }
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=".repeat(70));
        System.out.println("  LA MESA - Filósofos Comensales con Semáforos");
        System.out.println("  " + NUM_ESTUDIANTES + " estudiantes | " +
                           NUM_ESTUDIANTES + " tenedores | Cada uno come " + VECES_COMER + " veces");
        System.out.println("=".repeat(70));

        Thread[] hilos = new Thread[NUM_ESTUDIANTES];

        for (int i = 0; i < NUM_ESTUDIANTES; i++) {
            final int id = i;
            hilos[i] = new Thread(() -> rutina(id), "Estudiante-" + (id + 1));
            hilos[i].start();
        }

        for (Thread h : hilos) h.join();

        System.out.println("=".repeat(70));
        System.out.println("  > Todos los estudiantes terminaron de cenar.");
        System.out.println("=".repeat(70));
    }

    // Rutina de cada estudiante
    static void rutina(int id) {
        int izq = id;                            // tenedor izquierdo
        int der = (id + 1) % NUM_ESTUDIANTES;    // tenedor derecho
        Random rnd = new Random();

        for (int vez = 1; vez <= VECES_COMER; vez++) {
            // ── ESTUDIAR ──────────────────────────────────────────────────
            actualizarEstado(id, "ESTUDIANDO");
            imprimirEstado("Estudiante " + (id+1) + " estudia (comida " + vez + "/" + VECES_COMER + ")");
            try {
                Thread.sleep(rnd.nextInt(1001) + 500); // 500-1500 ms
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }

            // ── ESPERAR TURNO (árbitro) ────────────────────────────────
            actualizarEstado(id, "ESPERANDO TENEDORES");
            try {
                arbitro.acquire(); // máximo N-1 compitiendo a la vez
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }

            // ── TOMAR TENEDOR IZQUIERDO ────────────────────────────────
            try {
                tenedor[izq].acquire();
                synchronized (tenedorLibre) { tenedorLibre[izq] = false; }
                imprimirEstado("Estudiante " + (id+1) + " tomó tenedor IZQUIERDO (" + (izq+1) + ")");

                // ── TOMAR TENEDOR DERECHO ──────────────────────────────
                tenedor[der].acquire();
                synchronized (tenedorLibre) { tenedorLibre[der] = false; }
                imprimirEstado("Estudiante " + (id+1) + " tomó tenedor DERECHO (" + (der+1) + ")");

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                arbitro.release();
                return;
            }

            // Liberar al árbitro una vez que ya se tienen ambos tenedores
            arbitro.release();

            // ── COMER ─────────────────────────────────────────────────
            actualizarEstado(id, "COMIENDO (" + vez + "/" + VECES_COMER + ")");
            imprimirEstado("Estudiante " + (id+1) + " COME por " + vez + "a vez");
            try {
                Thread.sleep(rnd.nextInt(1001) + 1000); // 1000-2000 ms
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            // ── SOLTAR TENEDORES ───────────────────────────────────────
            synchronized (tenedorLibre) {
                tenedorLibre[izq] = true;
                tenedorLibre[der] = true;
            }
            tenedor[izq].release();
            tenedor[der].release();
            imprimirEstado("Estudiante " + (id+1) + " soltó tenedores " +
                           (izq+1) + " y " + (der+1));
        }

        // ── RETIRARSE ─────────────────────────────────────────────────
        actualizarEstado(id, "RETIRADO");
        imprimirEstado("Estudiante " + (id+1) + " SE RETIRA (comió " + VECES_COMER + " veces)");
    }

    // Actualizar estado textual del estudiante (sincronizado)
    static synchronized void actualizarEstado(int id, String estado) {
        estadoEstudiante[id] = estado;
    }

    // Imprimir estado completo de la mesa (mutex para evitar mezcla de salidas)
    static void imprimirEstado(String evento) {
        try {
            consolaMutex.acquire();

            System.out.println("\n── EVENTO: " + evento);

            // Estado de tenedores
            System.out.print("  Tenedores: ");
            synchronized (tenedorLibre) {
                for (int i = 0; i < NUM_ESTUDIANTES; i++) {
                    System.out.printf("T%d[%s] ", (i+1),
                        tenedorLibre[i] ? "LIBRE" : "EN USO");
                }
            }
            System.out.println();

            // Estado de cada estudiante
            System.out.println("  Estudiantes:");
            synchronized (estadoEstudiante) {
                for (int i = 0; i < NUM_ESTUDIANTES; i++) {
                    System.out.printf("    Estudiante %d: %s%n",
                        (i+1), estadoEstudiante[i]);
                }
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            consolaMutex.release();
        }
    }
}