#include <stdio.h>
#include <stdlib.h>
#include <pthread.h>
#include <unistd.h>

/*
*   DEFINICIÓN DE CONSTANTES
*   Número de transacciones que realizará cada cajero.
*/
#define TRANSACCIONES 20

/*
*   Variable global compartida que representa
*   el saldo de la cuenta bancaria.
*/
float saldo = 100.0;

/*
*   Mutex global para proteger el acceso concurrente
*   a la variable saldo (sección crítica).
*/
pthread_mutex_t mutex;

// Estructura que representa un cajero automático.

typedef struct {
    int monto;      //Cantidad fija que deposita o retira
    int tiempo;     //Tiempo de espera entre transacciones (microsegundos)
    int tipo;       //Tipo de transaccion (0=Depósito, 1=Retiro)
} Cajero;

/*
*   Configuración inicial de los cajeros.
*   Cada hilo trabajará con uno de estos registros.
*/

// RA: 2020 *3084* 9
Cajero cajeros[4] = {
    {3, 100000, 0},  // Cajero 1: Deposita Q3
    {2, 200000, 0},  // Cajero 2: Deposita Q2 (0=2)
    {8, 150000, 1},  // Cajero 3: Retira Q8
    {4, 250000, 1}   // Cajero 4: Retira Q4
};

/*
*   FUNCIÓN transaccion
*   Es ejecutada por cada hilo.
*   Simula múltiples depósitos o retiros
*   sobre el saldo compartido.
*/
void* transaccion(void* arg) {

    Cajero* cajero = (Cajero*)arg;

    for(int i = 0; i < TRANSACCIONES; i++) {

        /*
        *   INICIO DE SECCIÓN CRÍTICA
        *   Se bloquea el mutex para evitar
        *   condiciones de carrera sobre el saldo.
        */
        pthread_mutex_lock(&mutex);

        if(cajero->tipo == 0) {

            /*
            *   OPERACIÓN DE DEPÓSITO
            *   Se usa una variable temporal para simular
            *   el proceso de lectura-modificación-escritura.
            */
            float temp = saldo;
            temp += cajero->monto;
            saldo = temp;

            printf("Deposito de Q%d (Saldo: Q%.2f).\n\n", 
                cajero->monto, 
                saldo
            );

        } else {

            /*
            *   OPERACIÓN DE RETIRO
            *   Primero se verifica si existen fondos suficientes.
            */
            printf("Procesado: Retiro de Q%d ...\n", cajero->monto);

            if(saldo >= cajero->monto) {

                float temp = saldo;
                temp -= cajero->monto;
                saldo = temp;

                printf("    > Retiro de Q%d aceptado. (Saldo actual: Q%.2f).\n\n", 
                    cajero->monto, 
                    saldo
                );

            } else {

                printf("    > Retiro de Q%d rechazado (Fondos insuficientes, Saldo actual: Q%.2f).\n\n", 
                    cajero->monto,
                    saldo
                );
            }
        }

        /*
        *   FIN DE SECCIÓN CRÍTICA
        *   Se libera el mutex para permitir que
        *   otro hilo acceda al saldo.
        */
        pthread_mutex_unlock(&mutex);

        /*
        *   Simulación del tiempo de procesamiento
        *   del cajero antes de la siguiente transacción.
        */
        usleep(cajero->tiempo);
    }

    return NULL;
}

/*
*   FUNCIÓN PRINCIPAL
*   Inicializa el mutex, crea los hilos, 
*   espera su finalización y muestra el saldo final
*/
int main() {

    pthread_t hCajeros[4];

    // Inicialización del mutex
    pthread_mutex_init(&mutex, NULL);

    /*
    *   Creación de los hilos.
    *   Cada hilo ejecuta la función transaccion
    *   con un cajero diferente.
    */
    for(int i = 0; i < 4; i++) {
        pthread_create(&hCajeros[i], NULL, transaccion, &cajeros[i]);
    }

    /*
    *   Espera a que todos los cajeros
    *   finalicen sus transacciones.
    */
    for(int i = 0; i < 4; i++)
        pthread_join(hCajeros[i], NULL);

    // Muestra el saldo final de la cuenta
    printf("\n>> Saldo final: Q%.2f\n", saldo);

    // Destrucción del mutex antes de finalizar el programa
    pthread_mutex_destroy(&mutex);

    return 0;
}