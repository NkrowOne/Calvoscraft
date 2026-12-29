package main

import (
	"encoding/json"
	"errors"
	"io/fs"
	"os"
	"path/filepath"
	"slices"
	"strings"
)

// Desinstalar quita lo que puso este programa: sus archivos, el perfil del lanzador y la versión de Fabric.
// Las partidas, capturas, ajustes y mods del jugador se quedan donde están.
func (i *Instalador) Desinstalar() error {
	if i.LanzadorAbierto() {
		return fallo("Cierra el lanzador de Minecraft y vuelve a intentarlo.")
	}
	puesta, z, err := i.recordado()
	if err != nil {
		return err
	}
	z.Close()

	enUso := false
	for _, p := range i.perfiles() {
		otro, err := quitarPerfil(p, puesta.version())
		if err != nil {
			return err
		}
		enUso = enUso || otro
	}
	if !enUso {
		if err := os.RemoveAll(filepath.Dir(i.archivoDeVersion(puesta))); err != nil {
			return err
		}
	}

	lista, err := os.ReadFile(filepath.Join(i.Carpeta, registro))
	if err != nil {
		return err
	}
	// La lista y la copia van al final: si algo falla a medias, se puede repetir.
	puestos := append(strings.Split(strings.TrimSpace(string(lista)), "\n"), copia, registro, recuerdo)
	carpetas := []string{i.Carpeta}
	for _, relativa := range puestos {
		ruta, err := i.dentro(relativa)
		if err != nil {
			continue
		}
		if err := os.Remove(ruta); err != nil && !errors.Is(err, fs.ErrNotExist) {
			return fallo("No se puede quitar " + filepath.Base(ruta) + " porque está en uso. Cierra Minecraft y vuelve a intentarlo.")
		}
		for d := filepath.Dir(ruta); len(d) > len(i.Carpeta); d = filepath.Dir(d) {
			carpetas = append(carpetas, d)
		}
	}
	// De dentro afuera. Las que aún tengan algo del jugador no se borran: Remove solo quita carpetas vacías.
	slices.SortFunc(carpetas, func(a, b string) int { return len(b) - len(a) })
	for _, d := range slices.Compact(carpetas) {
		os.Remove(d)
	}
	return nil
}

// quitarPerfil borra el perfil CalvosCraft y dice si algún otro usa la misma versión.
func quitarPerfil(ruta, version string) (enUso bool, err error) {
	todo, lista, err := leerPerfiles(ruta)
	if err != nil {
		return false, err
	}
	delete(lista, perfil)
	for _, p := range lista {
		var otro struct {
			LastVersionID string `json:"lastVersionId"`
		}
		enUso = enUso || json.Unmarshal(p, &otro) == nil && otro.LastVersionID == version
	}
	return enUso, escribirPerfiles(ruta, todo, lista)
}
