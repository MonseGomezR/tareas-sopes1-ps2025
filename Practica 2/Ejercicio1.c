#include <stdio.h>
#include <stdlib.h>
#include <pthread.h>
#include <unistd.h>
#include <time.h>

/*
*   DEFINICIÓN DE CONSTANTES DEL SISTEMA
*   Se establecen cantidades de materiales, productores,
*   consumidores y rangos de valores aleatorios.
*/
#define NUM_MATERIALES 3
#define NUM_PRODUCTORES 3
#define NUM_CONSUMIDORES 6
#define MAX_RANDOM_PRODUCTORES 10
#define MIN_RANDOM_PRODUCTORES 1
#define MAX_RANDOM_CONSUMIDORES 3
#define MIN_RANDOM_CONSUMIDORES 1
#define ITERACIONES 20

// Mutex global para proteger el acceso a los materiales (sección crítica)
pthread_mutex_t mutex;

/*
*   Estructura que representa cada material almacenado en la bodega.
*   Incluye estadísticas para el reporte final.
*/
typedef struct {
    char nombre[30];          // Nombre del material
    int stock;                // Cantidad actual disponible
    int capacidad_max;        // Capacidad máxima permitida
    int total_producido;      // Total acumulado producido
    int total_consumido;      // Total acumulado consumido
    int veces_lleno;          // Veces que no se pudo producir por bodega llena
    int veces_vacio;          // Veces que no se pudo consumir por falta de stock
} Material;

/*
*   Inicialización de los materiales del sistema.
*   El stock inicial es 0 y la capacidad se define en tiempo de ejecución.
*/
Material materiales[NUM_MATERIALES] = {
    {"Trigo", 0, 0, 0, 0, 0, 0},
    {"Carne", 0, 0, 0, 0, 0, 0},
    {"Frutas", 0, 0, 0, 0, 0, 0}
};

/*
*   FUNCIÓN PRODUCTOR
*   Cada hilo productor genera cantidades aleatorias
*   e intenta agregarlas al material correspondiente.
*/
void* productor(void* arg) {

    int tipo = *(int*)arg; // Indica qué material produce

    for(int i = 0; i < ITERACIONES; i++) {

        // Generación de cantidad aleatoria dentro del rango definido
        int cantidad = rand() % 
            (MAX_RANDOM_PRODUCTORES - MIN_RANDOM_PRODUCTORES + 1) 
            + MIN_RANDOM_PRODUCTORES;

        // Inicio de sección crítica
        pthread_mutex_lock(&mutex);

        printf("Productor de %s quiere guardar %d unida(des)...\n",
            materiales[tipo].nombre,
            cantidad
        );

        // Verifica que no se exceda la capacidad máxima
        if(materiales[tipo].stock + cantidad <= materiales[tipo].capacidad_max) {

            materiales[tipo].stock += cantidad;
            materiales[tipo].total_producido += cantidad;

            printf("    > Se guarda %d unidad(es) de %s. (Stock actual: %d/%d).\n\n", 
                cantidad,
                materiales[tipo].nombre,
                materiales[tipo].stock,
                materiales[tipo].capacidad_max
            );
        } else {
            // Si la bodega está llena se registra el evento
            materiales[tipo].veces_lleno++;

            printf("    > La bodega de %s está llena. (Stock actual: %d/%d).\n\n", 
                materiales[tipo].nombre,
                materiales[tipo].stock,
                materiales[tipo].capacidad_max
            );
        }

        // Fin de sección crítica
        pthread_mutex_unlock(&mutex);

        // Simula tiempo de espera entre operaciones
        sleep(1);
    }

    return NULL;
}

/*
*   FUNCIÓN CONSUMIDOR
*   Cada hilo consumidor intenta retirar cantidades
*   aleatorias del material correspondiente.
*/
void* consumidor(void* arg) {

    int tipo = *(int*)arg; // Indica qué material consume

    for(int i = 0; i < ITERACIONES; i++) {

        // Generación de cantidad aleatoria dentro del rango definido
        int cantidad = rand() % 
            (MAX_RANDOM_CONSUMIDORES - MIN_RANDOM_CONSUMIDORES + 1) 
            + MIN_RANDOM_CONSUMIDORES;

        // Inicio de sección crítica
        pthread_mutex_lock(&mutex);

        printf("Consumidor de %s quiere retirar %d unida(des)...\n",
            materiales[tipo].nombre,
            cantidad
        );

        // Verifica que haya suficiente stock
        if(materiales[tipo].stock >= cantidad) {

            materiales[tipo].stock -= cantidad;
            materiales[tipo].total_consumido += cantidad;

            printf("    > Se retira %d unidad(es) de %s. (Stock actual: %d/%d).\n\n",
                cantidad,
                materiales[tipo].nombre,
                materiales[tipo].stock,
                materiales[tipo].capacidad_max
            );
        } else {
            // Si no hay suficiente stock se registra el evento
            materiales[tipo].veces_vacio++;

            printf("    > No hay stock suficiente de %s. (Stock actual: %d/%d).\n\n", 
                materiales[tipo].nombre,
                materiales[tipo].stock,
                materiales[tipo].capacidad_max
            );
        }

        // Fin de sección crítica
        pthread_mutex_unlock(&mutex);

        // Simula tiempo de espera entre operaciones
        sleep(1);
    }

    return NULL;
}

/*
*   FUNCIÓN PRINCIPAL
*   Inicializa el sistema, crea los hilos
*   y muestra el reporte final.
*/
int main() {

    srand(time(NULL)); // Inicializa la semilla de números aleatorios

    pthread_t hProductores[NUM_PRODUCTORES];
    pthread_t hConsumidores[NUM_CONSUMIDORES];

    // Inicialización del mutex
    pthread_mutex_init(&mutex, NULL);

    /*
    *   Solicita al usuario la capacidad máxima
    *   para cada material con validación de entrada.
    */
    for(int i = 0; i < NUM_MATERIALES; i++) {

        int valido;

        do {
            printf("Ingrese capacidad maxima para %s: ", materiales[i].nombre);
            valido = scanf("%d", &materiales[i].capacidad_max);

            if(valido != 1 || materiales[i].capacidad_max <= 0) {
                printf("Entrada invalida. Debe ingresar un numero mayor que 0.\n");
                while(getchar() != '\n'); // Limpia buffer
            }

        } while(valido != 1 || materiales[i].capacidad_max <= 0);
    }

    /*
    *    Arreglos que indican qué material maneja cada hilo.
    */
    int tipos_prod[3] = {0,1,2};
    int tipos_cons[6] = {0,0,1,1,2,2};

    // Creación de hilos productores
    for(int i = 0; i < NUM_PRODUCTORES; i++)
        pthread_create(&hProductores[i], NULL, productor, &tipos_prod[i]);

    // Creación de hilos consumidores
    for(int i = 0; i < NUM_CONSUMIDORES; i++)
        pthread_create(&hConsumidores[i], NULL, consumidor, &tipos_cons[i]);

    // Espera a que todos los productores finalicen
    for(int i = 0; i < NUM_PRODUCTORES; i++)
        pthread_join(hProductores[i], NULL);

    // Espera a que todos los consumidores finalicen
    for(int i = 0; i < NUM_CONSUMIDORES; i++)
        pthread_join(hConsumidores[i], NULL);

    /*
    *   REPORTE FINAL
    *   Muestra estadísticas acumuladas de cada material.
    */
    printf("\n===== REPORTE FINAL =====\n");

    for(int i = 0; i < NUM_MATERIALES; i++) {
        printf("\n> Material: %s\n", materiales[i].nombre);
        printf("> Total producido: %d\n", materiales[i].total_producido);
        printf("> Total consumido: %d\n", materiales[i].total_consumido);
        printf("> Veces sin stock: %d\n", materiales[i].veces_vacio);
        printf("> Veces bodega llena: %d\n", materiales[i].veces_lleno);
    }

    printf("\n=========================\n");

    // Destruye el mutex antes de finalizar
    pthread_mutex_destroy(&mutex);

    return 0;
}