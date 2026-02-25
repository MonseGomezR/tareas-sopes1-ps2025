#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <sys/types.h>
#include <sys/wait.h>

int main(int argc, char *argv[]) {

    if (argc != 2) {
        printf("Forma de uso: %s <ingreso_total>\n", argv[0]);
        return EXIT_FAILURE;
    }

    double ingreso = atof(argv[1]);

    //Validacion: Padre
    if (ingreso <= 0) {
        printf("Error: Ingrese un valor numérico positivo (mayor a 0).\n");
        return EXIT_FAILURE;
    }

    //Registro Academico: 202030849 = 2 1 2 1 (0=1)
    int d1 = 2;
    int d2 = 1;
    int d3 = 2;
    int d4 = 1;

    double sueldo = 85.0 * d1;
    double electricidad = 40.0 * d2;
    double agua = 15.0 * d3;
    double renta = 60.0 * d4;

    double total_gastos = sueldo + electricidad + agua + renta;

    pid_t pid1, pid2;

    //Hijo 1: Gastos Operativos
    pid1 = fork();
    if (pid1 == 0) {
        printf("Hijo 1: Gastos Operativos\n");
        printf("1.1 Sueldo: Q%.2f\n", sueldo);
        printf("1.2 Electricidad: Q%.2f\n", electricidad);
        printf("1.3 Agua: Q%.2f\n", agua);
        printf("1.4 Renta: Q%.2f\n", renta);
        printf("1.5 Total Gastos: Q%.2f\n", total_gastos);
        exit(EXIT_SUCCESS);
    }

    //Hijo 2: Ganancia Neta
    pid2 = fork();
    if (pid2 == 0) {
        double ganancia = ingreso - total_gastos;

        printf("Hijo 2: Ganancia Neta\n");
        printf("2.1 Ingreso: Q%.2f\n", ingreso);
        printf("2.2 Ganancia: Q%.2f\n", ganancia);

        if (ganancia > 0)
        {
            printf("Dia rentable :D\n");
            exit(EXIT_SUCCESS);
        }
        else if (ganancia < 0)
        {
            printf("Dia con perdida D:\n");
            exit(EXIT_FAILURE);
        }
        else
        {
            printf("Dia neutro :|\n");
            exit(EXIT_SUCCESS);
        }
    }

    //Padre espera a los hijos
    int status;
    for (int i = 0; i < 2; i++) {
        wait(&status);

        if (WIFEXITED(status))
        {
            int code = WEXITSTATUS(status);

            if (code == EXIT_SUCCESS)
                printf("Un proceso termino correctamente.\n");
            else
                printf("Un proceso reporto perdida.\n");
        }
    }

    return EXIT_SUCCESS;
}