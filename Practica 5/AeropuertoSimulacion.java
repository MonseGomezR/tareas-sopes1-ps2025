import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/**
 * Practica No.5 - Interbloqueo (Deadlock)
 * Sistemas Operativos 1 - Centro Universitario de Occidente
 * María Monserrat Gómez Rabatú - 202030849
 *
 * Simulacion de un aeropuerto con 2 pistas de aterrizaje/despegue.
 * Se presentan dos escenarios:
 *   1. CON deadlock -> adquisicion desordenada y bloqueante de secciones
 *   2. SIN deadlock -> adquisicion en orden global + estrategia "todo o nada"
 *
 * Las 4 condiciones de Coffman en el escenario CON deadlock:
 *   1. Exclusion mutua : Cada seccion solo puede usarla un avion a la vez.
 *   2. Retener y esperar : Un avion retiene una seccion mientras espera otra.
 *   3. No apropiacion : Nadie puede quitarle una seccion a un avion por la fuerza.
 *   4. Espera circular : Avion A espera seccion de Avion B, y B espera seccion de A.
 */
public class AeropuertoSimulacion {

    // ---------------------------------------------------------------
    // SECCION DE PISTA (recurso compartido)
    // ---------------------------------------------------------------

    /**
     * Representa una seccion individual de una pista.
     * Internamente usa ReentrantLock para controlar el acceso exclusivo.
     */
    static class SeccionPista {
        private final String nombre;
        private final ReentrantLock lock = new ReentrantLock();

        SeccionPista(String nombre) {
            this.nombre = nombre;
        }

        // Intenta adquirir sin bloquear. Devuelve true si lo logro.
        boolean intentarReservar() {
            return lock.tryLock();
        }

        /**
         * Intenta adquirir durante un tiempo maximo.
         * Devuelve true si lo logro antes del timeout.
         */
        boolean intentarReservarConTimeout(long ms) throws InterruptedException {
            return lock.tryLock(ms, TimeUnit.MILLISECONDS);
        }

        // Bloquea el hilo hasta adquirir la seccion (puede causar deadlock).
        void reservarBloqueando() {
            lock.lock();
        }

        // Libera la seccion si el hilo actual la posee.
        void liberar() {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }

        String getNombre()    { return nombre; }
        boolean estaOcupada() { return lock.isLocked(); }
    }

    // ---------------------------------------------------------------
    // PISTA (contiene varias secciones)
    // ---------------------------------------------------------------

    /**
     * Pista 1 (Norte-Sur) : secciones ARRIBA, GENERAL_NS, ABAJO
     * Pista 2 (Este-Oeste): secciones IZQUIERDA, GENERAL_EO, DERECHA
     */
    static class Pista {
        private final String nombre;
        private final SeccionPista[] secciones;

        Pista(String nombre, SeccionPista[] secciones) {
            this.nombre   = nombre;
            this.secciones = secciones;
        }

        String       getNombre()              { return nombre; }
        SeccionPista[] getSecciones()         { return secciones; }
        SeccionPista seccionAleatoria(Random r){ return secciones[r.nextInt(secciones.length)]; }
    }

    // ---------------------------------------------------------------
    // ESTADO GLOBAL
    // ---------------------------------------------------------------

    static final Object consoleLock = new Object();
    static final Map<String, String> estadoAviones = new LinkedHashMap<>();

    static void imprimirEstado(String evento) {
        synchronized (consoleLock) {
            System.out.println("\n>>> EVENTO: " + evento);
            System.out.println("    Estado de aviones:");
            estadoAviones.forEach((id, est) ->
                System.out.println("    " + id + " -> " + est));
            System.out.println("    " + "-".repeat(50));
        }
    }

    static void setEstado(String id, String estado) {
        synchronized (consoleLock) {
            estadoAviones.put(id, estado);
        }
    }

    // ---------------------------------------------------------------
    // ESCENARIO 1: CON DEADLOCK
    // ---------------------------------------------------------------

    /**
     * Avion que DESPEGA en el escenario con deadlock.
     *
     * Problema: toma una seccion inicial y luego llama reservarBloqueando()
     * sobre el resto en el orden arbitrario del arreglo. Si otro avion ya
     * tiene la seccion siguiente y espera la que este avion posee, se forma
     * el ciclo de espera (deadlock).
     */
    static class AvionDespegueDeadlock extends Thread {
        private final String id;
        private final Pista[] pistas;
        private final Random rnd = new Random();

        AvionDespegueDeadlock(String id, Pista[] pistas) {
            this.id = id; this.pistas = pistas;
        }

        @Override
        public void run() {
            try {
                // ETAPA 1: posicion inicial aleatoria
                Pista pista = pistas[rnd.nextInt(pistas.length)];
                SeccionPista primera = pista.seccionAleatoria(rnd);

                setEstado(id, "Esperando seccion inicial: " + primera.getNombre());
                imprimirEstado(id + " busca posicion inicial");

                primera.reservarBloqueando(); // bloquea hasta obtenerla
                setEstado(id, "Posicionado en " + primera.getNombre() + " [" + pista.getNombre() + "]");
                imprimirEstado(id + " tomo seccion: " + primera.getNombre());

                Thread.sleep(rnd.nextInt(800) + 400); // pre-despegue

                // ETAPA 2: carrera de despegue - adquiere el resto de forma bloqueante
                // DEADLOCK: orden no garantizado + bloqueo indefinido
                for (SeccionPista s : pista.getSecciones()) {
                    if (s != primera) {
                        setEstado(id, "Esperando seccion de carrera: " + s.getNombre());
                        imprimirEstado(id + " espera " + s.getNombre() + " para despegar");
                        s.reservarBloqueando(); // <-- puede bloquearse para siempre
                    }
                }

                setEstado(id, "DESPEGANDO por " + pista.getNombre());
                imprimirEstado(id + " DESPEGO");
                Thread.sleep(400);

                for (SeccionPista s : pista.getSecciones()) s.liberar();
                setEstado(id, "En vuelo (pista liberada)");
                imprimirEstado(id + " libero " + pista.getNombre());

            } catch (InterruptedException e) {
                setEstado(id, "INTERRUMPIDO por deadlock");
            }
        }
    }

    /**
     * Avion que ATERRIZA en el escenario con deadlock.
     *
     * Problema: adquiere secciones en el orden fijo del arreglo de forma
     * bloqueante. Puede tener la primera seccion y esperar la segunda
     * mientras un avion en tierra tiene la segunda y espera la primera.
     */
    static class AvionAterrizajeDeadlock extends Thread {
        private final String id;
        private final Pista[] pistas;
        private final Random rnd = new Random();

        AvionAterrizajeDeadlock(String id, Pista[] pistas) {
            this.id = id; this.pistas = pistas;
        }

        @Override
        public void run() {
            try {
                Pista pista = pistas[rnd.nextInt(pistas.length)];
                setEstado(id, "Aproximando a " + pista.getNombre());
                imprimirEstado(id + " eligio " + pista.getNombre());

                // Adquiere cada seccion en orden del arreglo, bloqueando si no esta libre
                for (SeccionPista s : pista.getSecciones()) {
                    setEstado(id, "Esperando seccion: " + s.getNombre());
                    imprimirEstado(id + " espera " + s.getNombre());
                    s.reservarBloqueando(); // <-- puede bloquearse para siempre
                    setEstado(id, "Reservo: " + s.getNombre());
                    imprimirEstado(id + " reservo " + s.getNombre());
                }

                setEstado(id, "ATERRIZANDO en " + pista.getNombre());
                imprimirEstado(id + " ATERRIZO");
                Thread.sleep(500);

                for (SeccionPista s : pista.getSecciones()) s.liberar();
                setEstado(id, "En tierra (pista liberada)");
                imprimirEstado(id + " libero " + pista.getNombre());

            } catch (InterruptedException e) {
                setEstado(id, "INTERRUMPIDO por deadlock");
            }
        }
    }

    // ---------------------------------------------------------------
    // ESCENARIO 2: SIN DEADLOCK
    // ---------------------------------------------------------------

    /**
     * Ordena las secciones alfabeticamente por nombre.
     * Al adquirirlas siempre en este orden global se rompe la espera circular.
     */
    static List<SeccionPista> ordenarSecciones(List<SeccionPista> lista) {
        List<SeccionPista> ordenadas = new ArrayList<>(lista);
        ordenadas.sort(Comparator.comparing(SeccionPista::getNombre));
        return ordenadas;
    }

    /**
     * Intenta adquirir una lista de secciones en orden usando timeout.
     * Si no logra alguna, libera todas las ya adquiridas y devuelve false.
     * Esto implementa la estrategia "todo o nada" que evita el deadlock.
     */
    static boolean adquirirTodoONada(List<SeccionPista> secciones, long timeoutMs)
            throws InterruptedException {
        List<SeccionPista> adquiridas = new ArrayList<>();
        for (SeccionPista s : secciones) {
            if (s.intentarReservarConTimeout(timeoutMs)) {
                adquiridas.add(s);
            } else {
                // No pudo adquirir esta seccion -> libera todo y reintenta despues
                for (SeccionPista a : adquiridas) a.liberar();
                return false;
            }
        }
        return true;
    }

    /**
     * Avion que DESPEGA sin deadlock.
     *
     * Solucion aplicada:
     *   - Etapa 1: usa tryLock() (sin bloqueo) para la seccion inicial.
     *   - Etapa 2: ordena las secciones restantes globalmente y usa "todo o nada" con timeout para adquirirlas.
     *   - Si no logra todo el conjunto, libera lo que tiene y reintenta.
     */
    static class AvionDespegueSinDeadlock extends Thread {
        private final String id;
        private final Pista[] pistas;
        private final Random rnd = new Random();

        private final int indice;

        AvionDespegueSinDeadlock(String id, Pista[] pistas, int indice) {
            this.id = id; this.pistas = pistas; this.indice = indice;
        }

        @Override
        public void run() {
            try {
                // Cada avion en tierra usa una pista distinta (por indice) para reducir contension
                Pista pista = pistas[indice % pistas.length];
                List<SeccionPista> todas = Arrays.asList(pista.getSecciones());

                // ETAPA 1: busca seccion inicial con tryLock (no bloquea)
                SeccionPista primera = null;
                List<SeccionPista> mezcladas = new ArrayList<>(todas);
                Collections.shuffle(mezcladas, rnd);

                setEstado(id, "Buscando seccion inicial en " + pista.getNombre());
                imprimirEstado(id + " busca posicion");

                while (primera == null) {
                    for (SeccionPista s : mezcladas) {
                        if (s.intentarReservar()) { primera = s; break; }
                    }
                    if (primera == null) {
                        setEstado(id, "Sin seccion disponible, reintentando...");
                        Thread.sleep(150);
                    }
                }

                setEstado(id, "Posicionado en " + primera.getNombre());
                imprimirEstado(id + " tomo seccion inicial: " + primera.getNombre());

                Thread.sleep(rnd.nextInt(600) + 200); // pre-despegue

                // ETAPA 2: adquiere el resto en orden global con "todo o nada"
                List<SeccionPista> restantes = new ArrayList<>(todas);
                restantes.remove(primera);
                List<SeccionPista> ordenadas = ordenarSecciones(restantes);

                boolean listo = false;
                while (!listo) {
                    setEstado(id, "Intentando reservar carrera de despegue...");
                    imprimirEstado(id + " intenta adquirir resto de pista");
                    listo = adquirirTodoONada(ordenadas, 400);
                    if (!listo) {
                        setEstado(id, "No pudo reservar toda la pista, esperando...");
                        Thread.sleep(300 + rnd.nextInt(500));
                    }
                }

                setEstado(id, "DESPEGANDO por " + pista.getNombre());
                imprimirEstado(id + " DESPEGO exitosamente");
                Thread.sleep(400);

                for (SeccionPista s : todas) s.liberar();
                setEstado(id, "En vuelo (pista liberada)");
                imprimirEstado(id + " libero " + pista.getNombre());

            } catch (InterruptedException e) {
                setEstado(id, "INTERRUMPIDO");
            }
        }
    }

    /**
     * Avion que ATERRIZA sin deadlock.
     *
     * Solucion aplicada:
     *   - Elige una pista que tenga al menos una seccion libre.
     *   - Ordena todas las secciones globalmente.
     *   - Usa "todo o nada" con timeout para adquirirlas.
     *   - Si no logra todo el conjunto, libera y reintenta.
     */
    static class AvionAterrizajeSinDeadlock extends Thread {
        private final String id;
        private final Pista[] pistas;
        private final Random rnd = new Random();

        AvionAterrizajeSinDeadlock(String id, Pista[] pistas) {
            this.id = id; this.pistas = pistas;
        }

        @Override
        public void run() {
            try {
                setEstado(id, "Buscando pista para aterrizar");
                imprimirEstado(id + " busca pista de aterrizaje");

                List<SeccionPista> seccionesOrdenadas = null;
                Pista pistaElegida = null;

                // Reintenta hasta conseguir todas las secciones de alguna pista
                while (seccionesOrdenadas == null) {
                    List<Pista> opciones = new ArrayList<>(Arrays.asList(pistas));
                    Collections.shuffle(opciones, rnd);

                    for (Pista p : opciones) {
                        List<SeccionPista> ord = ordenarSecciones(
                                Arrays.asList(p.getSecciones()));
                        if (adquirirTodoONada(ord, 300)) {
                            seccionesOrdenadas = ord;
                            pistaElegida = p;
                            break;
                        }
                    }

                    if (seccionesOrdenadas == null) {
                        setEstado(id, "Ninguna pista disponible, esperando en circuito...");
                        Thread.sleep(200 + rnd.nextInt(200));
                    }
                }

                setEstado(id, "Aproximando a " + pistaElegida.getNombre());
                imprimirEstado(id + " eligio " + pistaElegida.getNombre() + " (secciones reservadas)");

                setEstado(id, "ATERRIZANDO en " + pistaElegida.getNombre());
                imprimirEstado(id + " ATERRIZO exitosamente");
                Thread.sleep(500);

                for (SeccionPista s : seccionesOrdenadas) s.liberar();
                setEstado(id, "En tierra (pista liberada)");
                imprimirEstado(id + " libero " + pistaElegida.getNombre());

            } catch (InterruptedException e) {
                setEstado(id, "INTERRUMPIDO");
            }
        }
    }

    // ---------------------------------------------------------------
    // MAIN
    // ---------------------------------------------------------------

    public static void main(String[] args) throws InterruptedException {

        int totalAviones = 0;
        int enTierra     = 0;
        int enAire       = 0;

        try (Scanner scanner = new Scanner(System.in)) {

            System.out.println("=".repeat(60));
            System.out.println("  SIMULACION DE AEROPUERTO - Interbloqueo (Deadlock)");
            System.out.println("  Sistemas Operativos 1 - USAC CUNOC");
            System.out.println("=".repeat(60));

            // Total de aviones: minimo 2, reintenta si el valor es invalido
            while (totalAviones < 2) {
                System.out.print("\nIngrese el numero total de aviones (minimo 2): ");
                try {
                    totalAviones = Integer.parseInt(scanner.nextLine().trim());
                    if (totalAviones < 2)
                        System.out.println("[ERROR] Debe ser al menos 2. Intente de nuevo.");
                } catch (NumberFormatException e) {
                    System.out.println("[ERROR] Ingrese un numero entero valido.");
                }
            }

            // Aviones en tierra: entre 1 y totalAviones-1
            boolean valido = false;
            while (!valido) {
                System.out.print("Aviones en tierra (despegando) [1 - " + (totalAviones - 1) + "]: ");
                try {
                    enTierra = Integer.parseInt(scanner.nextLine().trim());
                    if (enTierra < 1 || enTierra >= totalAviones)
                        System.out.println("[ERROR] Debe estar entre 1 y " + (totalAviones - 1) + ".");
                    else
                        valido = true;
                } catch (NumberFormatException e) {
                    System.out.println("[ERROR] Ingrese un numero entero valido.");
                }
            }

            enAire = totalAviones - enTierra;
            System.out.println("Aviones en el aire (aterrizando): " + enAire);

            // =======================================================
            // ESCENARIO 1: CON DEADLOCK
            // =======================================================

            /** 
             * Condiciones de Coffman que se cumplen:
             *  1. Exclusion mutua : una seccion = un avion a la vez."); 
             *  2. Retener y esperar : retiene su seccion y bloquea por otra.
             *  3. No apropiacion : nadie puede quitarle la seccion.
             *  4. Espera circular : A espera seccion de B, B espera seccion de A.
             */
            System.out.println("\n" + "=".repeat(60));
            System.out.println("  ESCENARIO 1: CON DEADLOCK");
            System.out.println("  (uso incorrecto: bloqueo indefinido sin orden garantizado)");
            System.out.println("=".repeat(60));
            
            estadoAviones.clear();

            SeccionPista[] secsDL = {
                new SeccionPista("ARRIBA"),    new SeccionPista("GENERAL_NS"),
                new SeccionPista("ABAJO"),     new SeccionPista("IZQUIERDA"),
                new SeccionPista("GENERAL_EO"),new SeccionPista("DERECHA")
            };
            Pista pista1DL = new Pista("Pista-1(Norte-Sur)",
                    new SeccionPista[]{ secsDL[0], secsDL[1], secsDL[2] });
            Pista pista2DL = new Pista("Pista-2(Este-Oeste)",
                    new SeccionPista[]{ secsDL[3], secsDL[4], secsDL[5] });
            Pista[] pistasDL = { pista1DL, pista2DL };

            List<Thread> hilosDL = new ArrayList<>();
            for (int i = 0; i < enTierra; i++) {
                String id = "Avion-T" + (i + 1);
                estadoAviones.put(id, "En tierra, esperando");
                hilosDL.add(new AvionDespegueDeadlock(id, pistasDL));
            }
            for (int i = 0; i < enAire; i++) {
                String id = "Avion-A" + (i + 1);
                estadoAviones.put(id, "En aire, aproximando");
                hilosDL.add(new AvionAterrizajeDeadlock(id, pistasDL));
            }

            for (Thread t : hilosDL) t.start();

            long fin = System.currentTimeMillis() + 7000;
            for (Thread t : hilosDL) {
                long rest = fin - System.currentTimeMillis();
                if (rest > 0) t.join(rest);
            }

            boolean hayDeadlock = hilosDL.stream().anyMatch(Thread::isAlive);
            if (hayDeadlock) {
                System.out.println("\n[!] DEADLOCK DETECTADO: hilos bloqueados tras 7 segundos.");
                System.out.println("    Interrumpiendo escenario 1...\n");
                hilosDL.forEach(Thread::interrupt);
            } else {
                System.out.println("\n[i] Escenario 1 termino sin deadlock esta ejecucion" +
                        " (es aleatorio, puede ocurrir en otras ejecuciones).");
            }

            Thread.sleep(800);

            // =======================================================
            // ESCENARIO 2: SIN DEADLOCK
            // =======================================================

            /** 
             * Solucion aplicada:
             *  1. Orden global : Secciones siempre adquiridas alfabeticamente.
             *  2. Todo o nada : Si no obtiene todo el conjunto, libera y reintenta.
             *  3. tryLock+timeout : nunca bloquea indefinidamente.
             *  4. Se rompe la condicion de espera circular > sin deadlock.
             */
            System.out.println("\n" + "=".repeat(60));
            System.out.println("  ESCENARIO 2: SIN DEADLOCK");
            System.out.println("  (orden global + estrategia todo-o-nada con timeout)");
            System.out.println("=".repeat(60));
            System.out.println();

            estadoAviones.clear();

            SeccionPista[] secsOK = {
                new SeccionPista("ARRIBA"),    new SeccionPista("GENERAL_NS"),
                new SeccionPista("ABAJO"),     new SeccionPista("IZQUIERDA"),
                new SeccionPista("GENERAL_EO"),new SeccionPista("DERECHA")
            };
            Pista pista1OK = new Pista("Pista-1(Norte-Sur)",
                    new SeccionPista[]{ secsOK[0], secsOK[1], secsOK[2] });
            Pista pista2OK = new Pista("Pista-2(Este-Oeste)",
                    new SeccionPista[]{ secsOK[3], secsOK[4], secsOK[5] });
            Pista[] pistasOK = { pista1OK, pista2OK };

            List<Thread> hilosOK = new ArrayList<>();
            for (int i = 0; i < enTierra; i++) {
                String id = "Avion-T" + (i + 1);
                estadoAviones.put(id, "En tierra, esperando");
                hilosOK.add(new AvionDespegueSinDeadlock(id, pistasOK, i));
            }
            for (int i = 0; i < enAire; i++) {
                String id = "Avion-A" + (i + 1);
                estadoAviones.put(id, "En aire, aproximando");
                hilosOK.add(new AvionAterrizajeSinDeadlock(id, pistasOK));
            }

            for (Thread t : hilosOK) t.start();
            for (Thread t : hilosOK) t.join();
        }

        System.out.println("\n[OK] Todos los aviones completaron su operacion sin deadlock.");
        System.out.println("=".repeat(60));
        System.out.println("  FIN DE LA SIMULACION");
        System.out.println("=".repeat(60));
        System.exit(0);
    }
}