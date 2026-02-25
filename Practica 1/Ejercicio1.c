#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <sys/types.h>
#include <sys/wait.h>

int main(int argc, char *argv[]) {

    if (argc != 2) {
        printf("Forma de uso: %s <cantidad_en_quetzales>\n", argv[0]);
        return EXIT_FAILURE;
    }

    double quetzales = atof(argv[1]);

    //Validacion: Padre
    if (quetzales <= 0) {
        printf("Error: Ingrese un valor numérico positivo (mayor a 0).\n");
        return EXIT_FAILURE;
    }

    pid_t pid1, pid2, pid3;

    //Hijo 1: USD
    pid1 = fork();
    if (pid1 == 0) {
        printf("Hijo 1: USD\n");
        printf("PID: %d / Padre PID: %d\n", getpid(), getppid());
        printf("USD: %.2f\n", quetzales / 7.75);
        exit(EXIT_SUCCESS);
    }

    //Hijo 2: MXN
    pid2 = fork();
    if (pid2 == 0) {
        printf("Hijo 2: MXN\n");
        printf("PID: %d | Padre PID: %d\n", getpid(), getppid());
        printf("MXN: %.2f\n", quetzales / 0.39);
        exit(EXIT_SUCCESS);
    }

    //Hijo 3 - EUR
    pid3 = fork();
    if (pid3 == 0) {
        printf("Hijo 3: EUR\n");
        printf("PID: %d | Padre PID: %d\n", getpid(), getppid());
        printf("EUR: %.2f\n", quetzales / 8.40);
        exit(EXIT_SUCCESS);
    }

    //Padre espera a los hijos
    for (int i = 0; i < 3; i++) {
        wait(NULL);
    }

    return EXIT_SUCCESS;
}