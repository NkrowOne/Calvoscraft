//go:build !windows

// En Mac y Linux la web ofrece otros lanzadores; esta versión sin ventana sirve para probar la instalación.
package main

import (
	"context"
	"flag"
	"fmt"
	"os"
	"path/filepath"
)

func main() {
	casa, _ := os.UserHomeDir()
	web := flag.String("web", webOficial, "de dónde bajar")
	carpeta := flag.String("carpeta", casa, "dónde están .minecraft y .calvoscraft")
	flag.Parse()
	direccion, err := webValida(*web)
	if err == nil {
		i := &Instalador{
			Web: direccion, Minecraft: filepath.Join(*carpeta, ".minecraft"), Carpeta: filepath.Join(*carpeta, ".calvoscraft"),
			Avisar: func(texto string, _ float64) { fmt.Printf("\r%-70s", texto) }, LanzadorAbierto: func() bool { return false },
		}
		err = i.Instalar(context.Background())
	}
	fmt.Println()
	if err != nil {
		fmt.Fprintln(os.Stderr, mensaje(err))
		os.Exit(1)
	}
	fmt.Println("Instalación completada. Selecciona el perfil CalvosCraft en el lanzador.")
}
