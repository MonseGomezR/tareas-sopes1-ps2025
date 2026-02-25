#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <sys/types.h>
#include <sys/wait.h>

int main(int argc, char *argv[]) {

    if (argc != 2) {
        printf("Forma de uso: %s <directorio>\n", argv[0]);
        return EXIT_FAILURE;
    }

    char *directorio = argv[1];

    pid_t pid;

    //Hijo 1: Listado del directorio
    pid = fork();
    if (pid == 0) {
        printf("Hijo 1: Listado del directorio\n");
        printf("PID: %d | Padre PID: %d\n", getpid(), getppid());

        execlp("ls", "ls", "-l", directorio, NULL);

        // Si execlp falla
        perror("Error al ejecutar ls");
        exit(EXIT_FAILURE);
    }

    //Padre espera al hijo
    int status;
    wait(&status);

    if (WIFEXITED(status)) {
        int code = WEXITSTATUS(status);

        if (code == EXIT_SUCCESS)
            printf("El proceso se ejecuto correctamente.\n");
        else
            printf("Hubo un error en la ejecucion.\n");
    }

    return EXIT_SUCCESS;
}