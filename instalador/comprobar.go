package main

import (
	"archive/zip"
	"context"
	"crypto/sha512"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"path"
	"path/filepath"
	"strings"
	"time"
)

// Copia de lo último que se instaló entero: sirve para comprobar sin volver a bajar nada, y también sin conexión.
const (
	recuerdo = "calvoscraft.json"
	copia    = "calvoscraft.mrpack"
)

type situacion int

const (
	faltaMinecraft situacion = iota
	sinInstalar
	porActualizar
	porReparar
	correcto
	programaViejo
	noSeSabe // sin conexión y sin nada instalado
)

// Informe es el resultado de comprobar la instalación.
type Informe struct {
	Situacion situacion
	SinRed    bool     // no se ha podido preguntar si hay una versión nueva
	Detalles  []string // para quien quiera saber más
}

// Comprobar mira si está todo y si cada archivo es el original. No cambia nada.
func (i *Instalador) Comprobar(ctx context.Context) Informe {
	var inf Informe
	anota := func(formato string, datos ...any) {
		inf.Detalles = append(inf.Detalles, fmt.Sprintf(formato, datos...))
	}

	perfiles := i.perfiles()
	if len(perfiles) == 0 {
		anota("Lanzador de Minecraft: no encontrado")
		return inf
	}
	anota("Lanzador de Minecraft: correcto")

	actual, err := i.pedirReceta(ctx)
	if errors.Is(err, errAntiguo) {
		inf.Situacion = programaViejo
		return inf
	}
	inf.SinRed = err != nil
	puesta, z, err := i.recordado()
	if err != nil {
		anota("CalvosCraft: sin instalar")
		inf.Situacion = sinInstalar
		if inf.SinRed {
			inf.Situacion = noSeSabe
		}
		return inf
	}
	defer z.Close()

	switch {
	case inf.SinRed:
		anota("Versión instalada: sin comprobar, no hay conexión")
	case actual != puesta:
		anota("Versión instalada: hay una más reciente")
		inf.Situacion = porActualizar
		return inf
	default:
		anota("Versión instalada: la actual")
	}

	mal := i.archivosMal(&z.Reader)
	if h, _ := huellaDe(i.archivoDeVersion(puesta)); h != puesta.Fabric.Sha512 {
		mal = append(mal, puesta.version())
	}
	for _, p := range perfiles {
		if !i.perfilBien(p, puesta.version()) {
			mal = append(mal, "perfil CalvosCraft del lanzador")
			break
		}
	}
	inf.Situacion = correcto
	if len(mal) > 0 {
		inf.Situacion = porReparar
		for _, m := range mal {
			anota("Falta o está dañado: %s", m)
		}
	} else {
		anota("Archivos: todos correctos")
	}
	anota("Carpeta: %s", i.Carpeta)
	return inf
}

// archivosMal da los archivos del paquete que faltan o no son los originales.
func (i *Instalador) archivosMal(z *zip.Reader) (mal []string) {
	mira := func(relativa, sha string) {
		ruta, err := i.dentro(relativa)
		if err == nil {
			if h, _ := huellaDe(ruta); h == strings.ToLower(sha) {
				return
			}
		}
		mal = append(mal, path.Base(relativa))
	}
	lista, err := leerIndice(z)
	if err != nil {
		return []string{copia}
	}
	for _, m := range lista.Files {
		mira(m.Path, m.Hashes["sha512"])
	}
	for _, f := range z.File {
		if relativa, si := strings.CutPrefix(f.Name, "overrides/"); si && !f.FileInfo().IsDir() {
			mira(relativa, huellaDentro(f))
		}
	}
	return mal
}

func huellaDentro(f *zip.File) string {
	r, err := f.Open()
	if err != nil {
		return ""
	}
	defer r.Close()
	h := sha512.New()
	if _, err := io.Copy(h, r); err != nil {
		return ""
	}
	return hex.EncodeToString(h.Sum(nil))
}

func (i *Instalador) perfilBien(ruta, version string) bool {
	var todo struct {
		Profiles map[string]struct {
			GameDir       string `json:"gameDir"`
			LastVersionID string `json:"lastVersionId"`
		} `json:"profiles"`
	}
	datos, err := os.ReadFile(ruta)
	if err != nil || json.Unmarshal([]byte(strings.TrimPrefix(string(datos), "\ufeff")), &todo) != nil {
		return false
	}
	p := todo.Profiles[perfil]
	return p.GameDir == i.Carpeta && p.LastVersionID == version
}

// Preparar deja el perfil CalvosCraft como el último usado, que es el que el lanzador enseña al abrirse.
// Si el lanzador ya está abierto no se toca nada.
func (i *Instalador) Preparar() error {
	puesta, z, err := i.recordado()
	if err != nil {
		return err
	}
	z.Close()
	if i.LanzadorAbierto() {
		return nil
	}
	for _, p := range i.perfiles() {
		if err := i.ponerPerfil(p, puesta.version(), time.Now()); err != nil {
			return err
		}
	}
	return nil
}

// Servidor dice en una frase si el servidor está encendido. Vacía si no se sabe.
func (i *Instalador) Servidor(ctx context.Context) string {
	var e struct {
		EnLinea   *bool `json:"enLinea"`
		Jugadores int   `json:"jugadores"`
		Maximo    int   `json:"maximo"`
	}
	datos, err := i.leer(ctx, i.Web+"/api/estado", 1<<10)
	switch {
	case err != nil || json.Unmarshal(datos, &e) != nil || e.EnLinea == nil:
		return ""
	case *e.EnLinea:
		return fmt.Sprintf("Servidor en línea: %d de %d jugadores", e.Jugadores, e.Maximo)
	default:
		return "El servidor no está disponible en este momento"
	}
}

// --- La receta: qué hay que tener instalado ---

func (i *Instalador) pedirReceta(ctx context.Context) (r receta, err error) {
	datos, err := i.leer(ctx, i.Web+"/descargas/instalador.json", 1<<20)
	if err != nil {
		return r, err
	}
	return leerReceta(datos)
}

func leerReceta(datos []byte) (r receta, err error) {
	if json.Unmarshal(datos, &r) != nil || r.Formato != 1 {
		return r, errAntiguo
	}
	if v := r.version(); !filepath.IsLocal(v) || strings.ContainsAny(v, `/\`) {
		return r, fmt.Errorf("versión no válida: %q", v)
	}
	return r, nil
}

func (i *Instalador) archivoDeVersion(r receta) string {
	return filepath.Join(i.Minecraft, "versions", r.version(), r.version()+".json")
}

func (i *Instalador) recordar(r receta, mrpack string) error {
	paquete, err := os.ReadFile(mrpack)
	if err != nil {
		return err
	}
	if err := escribir(filepath.Join(i.Carpeta, copia), paquete); err != nil {
		return err
	}
	datos, err := aJSON(r)
	if err != nil {
		return err
	}
	return escribir(filepath.Join(i.Carpeta, recuerdo), datos)
}

func (i *Instalador) recordado() (r receta, z *zip.ReadCloser, err error) {
	datos, err := os.ReadFile(filepath.Join(i.Carpeta, recuerdo))
	if err != nil {
		return r, nil, err
	}
	if r, err = leerReceta(datos); err != nil {
		return r, nil, err
	}
	z, err = zip.OpenReader(filepath.Join(i.Carpeta, copia))
	return r, z, err
}
