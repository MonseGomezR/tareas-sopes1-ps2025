#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
#include <unistd.h>

// Constantes
#define MAX_PRODUCTOS 10
#define MAX_NOMBRE 50
#define MAX_DIAS 4          // Días de operación normal en escenario A

// Variable compartida
volatile int turno = 0;     // 0 = Sucursal 1, 1 = Sucursal 2

// Estructura de producto
typedef struct {
    char nombre[MAX_NOMBRE];
    int cantidad;
} Producto;

// Estructura de pedido
typedef struct {
    int sucursal;                     // 1 o 2 
    int dia;
    Producto productos[MAX_PRODUCTOS];
    int num_productos;
    int sin_pedido;                   // 1
} Pedido;

// Arreglo global de pedidos registrados
Pedido historial[100];
int    total_pedidos = 0;

// Mutex para proteger salida en consola
pthread_mutex_t mutex_print = PTHREAD_MUTEX_INITIALIZER;

// Flags de control de escenarios
volatile int sucursal1_activa = 1;      // 0 = en mantenimiento
volatile int simulacion_activa = 1;     // 0 = terminar hilos
volatile int dias_ejecutados = 0;

// =====  UTILIDADES DE VISUALIZACIÓN  =====
void imprimir_separador(char c, int ancho) {
    for (int i = 0; i < ancho; i++) putchar(c);
    putchar('\n');
}

void imprimir_encabezado(const char *titulo) {
    imprimir_separador('=', 60);
    printf("  %s\n", titulo);
    imprimir_separador('=', 60);
}

void imprimir_estado_turno() {
    printf("\n  [TURNO ACTUAL] --> Sucursal %d\n", turno + 1);
    imprimir_separador('-', 60);
}

void imprimir_pedido(Pedido *p) {
    printf("\n  [DIA %d] Sucursal %d accede al sistema de bodega\n", p->dia, p->sucursal);
    imprimir_separador('-', 40);
    if (p->sin_pedido) {
        printf("  >> Sin pedido este día.\n");
    } else {
        printf("  Productos solicitados:\n");
        for (int i = 0; i < p->num_productos; i++) {
            printf("    %-25s  Cantidad: %d\n", p->productos[i].nombre, p->productos[i].cantidad);
        }
    }
    imprimir_separador('-', 40);
}

// =====  VALIDACIÓN DE ENTRADAS  =====
int leer_entero(const char *prompt, int min, int max) {
    int  valor;
    char buf[64];
    while (1) {
        printf("%s", prompt);
        if (fgets(buf, sizeof(buf), stdin) == NULL) continue;

        // Eliminar salto de línea
        buf[strcspn(buf, "\n")] = '\0';

        // Verificar que solo haya dígitos (y posible signo)
        int inicio = (buf[0] == '-' || buf[0] == '+') ? 1 : 0;
        int valido = 1;
        if (buf[inicio] == '\0') valido = 0;
        for (int i = inicio; buf[i] != '\0'; i++) {
            if (buf[i] < '0' || buf[i] > '9') { valido = 0; break; }
        }
        if (!valido) {
            printf("  [ERROR] Ingrese un número entero válido.\n");
            continue;
        }
        valor = atoi(buf);
        if (valor < min || valor > max) {
            printf("  [ERROR] Valor fuera de rango [%d - %d].\n", min, max);
            continue;
        }
        return valor;
    }
}

void leer_cadena(const char *prompt, char *dest, int max_len) {
    char buf[256];
    while (1) {
        printf("%s", prompt);
        if (fgets(buf, sizeof(buf), stdin) == NULL) continue;
        buf[strcspn(buf, "\n")] = '\0';
        if (strlen(buf) == 0) {
            printf("  [ERROR] El nombre no puede estar vacío.\n");
            continue;
        }
        strncpy(dest, buf, max_len - 1);
        dest[max_len - 1] = '\0';
        return;
    }
}

// =====  LÓGICA DE SOLICITUD A BODEGA  =====
void solicitar_bodega(int id_sucursal, int dia) {

    // PROTOCOLO DE ENTRADA: espera activa
    while (turno != id_sucursal) {
        // Sucursal bloqueada esperando su turno

        pthread_mutex_lock(&mutex_print);
        printf("  [Sucursal %d | Dia %d] Esperando turno...\n",
               id_sucursal + 1, dia);
        pthread_mutex_unlock(&mutex_print);
        sleep(1);

        // Si la otra sucursal está en mantenimiento, el turno nunca cambiará → bloqueo infinito (falla de diseño)
        if (!sucursal1_activa && id_sucursal == 1) {
            pthread_mutex_lock(&mutex_print);
            printf("\n");
            imprimir_separador('*', 60);
            printf("  [FALLA CRITICA] Sucursal 1 en mantenimiento.\n");
            printf("  Sucursal 2 BLOQUEADA indefinidamente.\n");
            printf("  El turno nunca sera transferido.\n");
            imprimir_separador('*', 60);
            pthread_mutex_unlock(&mutex_print);
            pthread_exit(NULL);   // hilo termina bloqueado
        }
    }

    // REGIÓN CRÍTICA
    pthread_mutex_lock(&mutex_print);

    Pedido p;
    memset(&p, 0, sizeof(Pedido));
    p.sucursal = id_sucursal + 1;
    p.dia = dia;
    p.sin_pedido = 0;
    p.num_productos = 0;

    printf("\n");
    imprimir_separador('*', 60);
    printf("  [ACCESO CONCEDIDO] Sucursal %d - Dia %d\n", id_sucursal + 1, dia);
    imprimir_separador('*', 60);

    int opcion = leer_entero("  Desea realizar un pedido? (1 = Si / 0 = No): ", 0, 1);

    if (opcion == 0) {
        p.sin_pedido = 1;
        printf("  >> Sucursal %d no realiza pedido el dia %d.\n", id_sucursal + 1, dia);
    } else {
        int n = leer_entero( "  Cuantos productos desea pedir? (1 - 10): ", 1, MAX_PRODUCTOS);
        p.num_productos = n;
        for (int i = 0; i < n; i++) {
            printf("  -- Producto %d --\n", i + 1);
            leer_cadena("    Nombre del producto : ", p.productos[i].nombre, MAX_NOMBRE);
            p.productos[i].cantidad = leer_entero( "    Cantidad            : ", 1, 9999);
        }
        imprimir_pedido(&p);
    }

    // Guardar en historial
    historial[total_pedidos++] = p;

    pthread_mutex_unlock(&mutex_print);
    // FIN REGIÓN CRÍTICA

    // PROTOCOLO DE SALIDA: transferir turno
    turno = 1 - id_sucursal;   // alterna 0→1 o 1→0
    pthread_mutex_lock(&mutex_print);
    printf("  [Sucursal %d] Turno transferido a Sucursal %d.\n", id_sucursal + 1, turno + 1);
    pthread_mutex_unlock(&mutex_print);
}

// =====  HILOS DE CADA SUCURSAL  =====
void *hilo_sucursal1(void *arg) {
    int dias = *(int *)arg;
    for (int d = 1; d <= dias && simulacion_activa; d++) {
        if (!sucursal1_activa) {
            pthread_mutex_lock(&mutex_print);
            printf("\n  [Sucursal 1] En mantenimiento, no opera el dia %d.\n", d);
            pthread_mutex_unlock(&mutex_print);
            sleep(2);
            continue;
        }
        solicitar_bodega(0, d);
        dias_ejecutados++;
        sleep(1);
    }
    return NULL;
}

void *hilo_sucursal2(void *arg) {
    int dias = *(int *)arg;
    for (int d = 1; d <= dias && simulacion_activa; d++) {
        solicitar_bodega(1, d);
        dias_ejecutados++;
        sleep(1);
    }
    return NULL;
}

// ===== REPORTE FINAL  =====
void mostrar_reporte() {
    printf("\n");
    imprimir_encabezado("REPORTE FINAL DE PEDIDOS A BODEGA");
    if (total_pedidos == 0) {
        printf("  No se registraron pedidos.\n");
    }
    for (int i = 0; i < total_pedidos; i++) {
        imprimir_pedido(&historial[i]);
    }
    imprimir_separador('=', 60);
}

// =====  MENÚ PRINCIPAL  =====
void menu_escenario_a() {
    imprimir_encabezado("ESCENARIO A: Operacion Normal");
    printf("  Ambas sucursales alternan el acceso a bodega.\n");
    printf("  Turno inicial: Sucursal 1\n\n");

    turno         = 0;
    total_pedidos = 0;
    simulacion_activa  = 1;
    sucursal1_activa   = 1;
    dias_ejecutados    = 0;

    int dias = leer_entero("  Cuantos días desea simular? (1 - 4): ", 1, MAX_DIAS);

    pthread_t t1, t2;
    pthread_create(&t1, NULL, hilo_sucursal1, &dias);
    pthread_create(&t2, NULL, hilo_sucursal2, &dias);
    pthread_join(t1, NULL);
    pthread_join(t2, NULL);

    mostrar_reporte();
}

void menu_escenario_b() {
    imprimir_encabezado("ESCENARIO B: Falla Critica - Sucursal 1 en Mantenimiento");
    printf("  La Sucursal 1 entra en mantenimiento.\n");
    printf("  El turno inicial es de Sucursal 2.\n");
    printf("  Demostración de BLOQUEO INFINITO.\n\n");

    turno = 1;              // turno le corresponde a Sucursal 2
    total_pedidos = 0;
    simulacion_activa = 1;
    sucursal1_activa = 0;   // Sucursal 1 INACTIVA
    dias_ejecutados = 0;

    // Sucursal 2 opera un día y luego espera el turno que nunca llega
    int dias = 2;
    pthread_t t1, t2;
    pthread_create(&t1, NULL, hilo_sucursal1, &dias);
    pthread_create(&t2, NULL, hilo_sucursal2, &dias);
    pthread_join(t1, NULL);
    pthread_join(t2, NULL);

    mostrar_reporte();
}

int main() {
    imprimir_encabezado("Sistema de Solicitudes a Bodega");

    int opcion;
    do {
        printf("\n  MENU PRINCIPAL\n");
        imprimir_separador('-', 40);
        printf("  1. Escenario A - Operacion Normal\n");
        printf("  2. Escenario B - Falla Critica (Mantenimiento)\n");
        printf("  3. Salir\n");
        imprimir_separador('-', 40);
        opcion = leer_entero("  Seleccione una opcion: ", 1, 3);

        switch (opcion) {
            case 1: menu_escenario_a(); break;
            case 2: menu_escenario_b(); break;
            case 3:
                printf("\n  Cerrando sistema de bodega. Hasta luego.\n\n");
            break;
        }
    } while (opcion != 3);

    pthread_mutex_destroy(&mutex_print);
    return 0;
}