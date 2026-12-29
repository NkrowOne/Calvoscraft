// Instala, comprueba y abre el modpack de CalvosCraft en el lanzador oficial de Minecraft.
//
// Lo que hay que instalar no va dentro del programa: lo pregunta a la web. Así el programa no cambia
// cuando cambia el modpack, y Windows no lo trata cada vez como un archivo desconocido.
package main

import (
	"archive/zip"
	"bytes"
	"context"
	"crypto/sha512"
	_ "embed"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"net/http"
	"net/url"
	"os"
	"path"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

const (
	webOficial = "https://minecraft.calvos.gg"
	perfil     = "calvoscraft"
	registro   = "calvoscraft-instalado.txt"
	aLaVez     = 4
	espera     = 45 * time.Second
)

//go:embed recursos/icono.png
var icono []byte

// Servidores de los que se admiten mods: los mismos que admite el formato .mrpack.
var fuentes = []string{"cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com"}

// fallo es un error que se le enseña tal cual al jugador.
type fallo string

func (f fallo) Error() string { return string(f) }

const (
	errSinLanzador = fallo("No se ha encontrado el lanzador de Minecraft. Ábrelo una vez con tu cuenta, ciérralo y pulsa Reintentar.")
	errAntiguo     = fallo("Este programa ya no es la versión actual. Descárgalo de nuevo en minecraft.calvos.gg.")
)

// Instalador sabe dónde está cada cosa. Avisar recibe el texto y lo que va hecho, de 0 a 1.
type Instalador struct {
	Web       string // de dónde se baja
	Minecraft string // carpeta .minecraft del jugador: solo se añaden la versión de Fabric y el perfil
	Carpeta   string // carpeta propia, con los mods y los ajustes
	Memoria   uint64 // del ordenador, en bytes
	Avisar    func(texto string, hecho float64)
	// LanzadorAbierto dice si hay que cerrar el lanzador antes de tocar sus perfiles.
	LanzadorAbierto func() bool

	total, bajado    atomic.Int64 // bytes; total es 0 hasta que se sabe
	archivos, listos atomic.Int64
}

type archivo struct {
	Archivo string `json:"archivo"`
	Sha512  string `json:"sha512"`
	Tamano  int64  `json:"tamano"`
}

// receta es lo que contesta la web en /descargas/instalador.json.
type receta struct {
	Formato int     `json:"formato"`
	Paquete archivo `json:"paquete"`
	Fabric  archivo `json:"fabric"` // su nombre sin .json es el de la versión
}

// version es el nombre de la versión de Fabric en el lanzador.
func (r receta) version() string { return strings.TrimSuffix(r.Fabric.Archivo, ".json") }

// indice es la lista de mods de un .mrpack.
type indice struct {
	Files []struct {
		Path      string            `json:"path"`
		Hashes    map[string]string `json:"hashes"`
		Downloads []string          `json:"downloads"`
		FileSize  int64             `json:"fileSize"`
	} `json:"files"`
}

// Instalar lo hace todo. Repetirlo actualiza o repara.
func (i *Instalador) Instalar(ctx context.Context) error {
	perfiles := i.perfiles()
	if len(perfiles) == 0 {
		return errSinLanzador
	}

	i.Avisar("Comprobando la versión disponible…", 0)
	r, err := i.pedirReceta(ctx)
	if err != nil {
		return err
	}
	temporal, err := os.MkdirTemp("", "calvoscraft-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(temporal)
	mrpack := filepath.Join(temporal, "paquete.zip")
	if err := i.bajar(ctx, i.deLaWeb(r.Paquete), mrpack, r.Paquete.Sha512); err != nil {
		return err
	}
	if err := i.bajar(ctx, i.deLaWeb(r.Fabric), i.archivoDeVersion(r), r.Fabric.Sha512); err != nil {
		return err
	}
	z, err := zip.OpenReader(mrpack)
	if err != nil {
		return err
	}
	defer z.Close()

	puestos, err := i.ponerMods(ctx, &z.Reader)
	if err != nil {
		return err
	}
	ajustes, err := i.ponerAjustes(&z.Reader)
	if err != nil {
		return err
	}
	if err := i.quitarViejos(append(puestos, ajustes...)); err != nil {
		return err
	}

	for i.LanzadorAbierto() {
		i.Avisar("Para finalizar, cierra el lanzador de Minecraft.", 1)
		select {
		case <-ctx.Done():
			return ctx.Err()
		case <-time.After(time.Second):
		}
	}
	for _, p := range perfiles {
		if err := i.ponerPerfil(p, r.version(), time.Now()); err != nil {
			return err
		}
	}
	return i.recordar(r, mrpack)
}

// perfiles da los archivos de perfiles que existen: uno el del lanzador clásico y otro el de la tienda de Microsoft.
func (i *Instalador) perfiles() []string {
	var hay []string
	for _, n := range []string{"launcher_profiles.json", "launcher_profiles_microsoft_store.json"} {
		if p := filepath.Join(i.Minecraft, n); existe(p) {
			hay = append(hay, p)
		}
	}
	return hay
}

func leerIndice(z *zip.Reader) (lista indice, err error) {
	f, err := z.Open("modrinth.index.json")
	if err != nil {
		return lista, err
	}
	defer f.Close()
	return lista, json.NewDecoder(f).Decode(&lista)
}

func (i *Instalador) ponerMods(ctx context.Context, z *zip.Reader) ([]string, error) {
	lista, err := leerIndice(z)
	if err != nil {
		return nil, err
	}
	total := i.bajado.Load()
	for _, m := range lista.Files {
		total += m.FileSize
	}
	i.total.Store(total)
	i.archivos.Store(int64(len(lista.Files)))
	i.listos.Store(0)

	ctx, parar := context.WithCancelCause(ctx)
	defer parar(nil)
	var grupo sync.WaitGroup
	turno := make(chan struct{}, aLaVez)
	var puestos []string
	for _, m := range lista.Files {
		destino, err := i.dentro(m.Path)
		if err != nil {
			parar(err)
			break
		}
		if len(m.Downloads) == 0 || !fuenteAdmitida(m.Downloads[0]) || m.Hashes["sha512"] == "" {
			parar(fmt.Errorf("mod sin dirección o sin huella: %s", m.Path))
			break
		}
		puestos = append(puestos, m.Path)
		grupo.Go(func() {
			select {
			case turno <- struct{}{}:
			case <-ctx.Done():
				return
			}
			defer func() { <-turno }()
			if err := i.bajar(ctx, m.Downloads[0], destino, m.Hashes["sha512"]); err != nil {
				parar(err)
				return
			}
			i.listos.Add(1)
			i.sumar(0)
		})
	}
	grupo.Wait()
	return puestos, context.Cause(ctx)
}

// ponerAjustes copia lo que el paquete lleva dentro. Las opciones del juego y la lista de servidores van en
// configureddefaults/: el mod Configured Defaults las pone solo si el jugador aún no las tiene.
func (i *Instalador) ponerAjustes(z *zip.Reader) ([]string, error) {
	var puestos []string
	for _, f := range z.File {
		relativa, si := strings.CutPrefix(f.Name, "overrides/")
		if !si || f.FileInfo().IsDir() {
			continue
		}
		destino, err := i.dentro(relativa)
		if err != nil {
			return nil, err
		}
		r, err := f.Open()
		if err != nil {
			return nil, err
		}
		datos, err := io.ReadAll(r)
		r.Close()
		if err != nil {
			return nil, err
		}
		if err := escribir(destino, datos); err != nil {
			return nil, err
		}
		puestos = append(puestos, relativa)
	}
	return puestos, nil
}

// quitarViejos borra los mods que puso una versión anterior y ya no van. Los que haya añadido el jugador se quedan.
func (i *Instalador) quitarViejos(puestos []string) error {
	lista := filepath.Join(i.Carpeta, registro)
	antes, err := os.ReadFile(lista)
	if err != nil && !errors.Is(err, fs.ErrNotExist) {
		return err
	}
	for viejo := range strings.SplitSeq(strings.ReplaceAll(string(antes), "\r", ""), "\n") {
		if !strings.HasPrefix(viejo, "mods/") || slices.Contains(puestos, viejo) {
			continue
		}
		if ruta, err := i.dentro(viejo); err == nil {
			if err := os.Remove(ruta); err != nil && !errors.Is(err, fs.ErrNotExist) {
				return err
			}
		}
	}
	return escribir(lista, []byte(strings.Join(puestos, "\n")+"\n"))
}

// ponerPerfil añade o actualiza el perfil CalvosCraft y deja todo lo demás igual. La primera vez guarda una copia.
func (i *Instalador) ponerPerfil(ruta, version string, ahora time.Time) error {
	todo, lista, err := leerPerfiles(ruta)
	if err != nil {
		return err
	}
	mio := map[string]any{}
	fecha := ahora.UTC().Format("2006-01-02T15:04:05.000Z")
	p, hay := lista[perfil]
	if !hay {
		antes, err := os.ReadFile(ruta)
		if err != nil {
			return err
		}
		if err := escribir(ruta+".antes-de-calvoscraft", antes); err != nil {
			return err
		}
	}
	if !hay || json.Unmarshal(p, &mio) != nil {
		mio = map[string]any{"name": "CalvosCraft", "type": "custom", "created": fecha, "icon": "data:image/png;base64," + base64.StdEncoding.EncodeToString(icono)}
		// Con 8 GB o más, 4 GB para el juego: con los 2 de serie el modpack va justo.
		if i.Memoria >= 7<<30 {
			mio["javaArgs"] = "-Xmx4G"
		}
	}
	mio["gameDir"], mio["lastVersionId"], mio["lastUsed"] = i.Carpeta, version, fecha

	if lista[perfil], err = aJSON(mio); err != nil {
		return err
	}
	return escribirPerfiles(ruta, todo, lista)
}

// leerPerfiles separa los perfiles del resto del archivo del lanzador, sin interpretar nada más.
func leerPerfiles(ruta string) (todo, lista map[string]json.RawMessage, err error) {
	datos, err := os.ReadFile(ruta)
	if err != nil {
		return nil, nil, err
	}
	todo, lista = map[string]json.RawMessage{}, map[string]json.RawMessage{}
	if err := json.Unmarshal(bytes.TrimPrefix(datos, []byte("\ufeff")), &todo); err != nil {
		return nil, nil, fallo("La lista de perfiles del lanzador está dañada. Ábrelo, ciérralo y pulsa Reintentar.")
	}
	if p, hay := todo["profiles"]; hay {
		err = json.Unmarshal(p, &lista)
	}
	return todo, lista, err
}

func escribirPerfiles(ruta string, todo, lista map[string]json.RawMessage) (err error) {
	if todo["profiles"], err = aJSON(lista); err != nil {
		return err
	}
	datos, err := aJSON(todo)
	if err != nil {
		return err
	}
	return escribir(ruta, datos)
}

func aJSON(v any) ([]byte, error) {
	var b bytes.Buffer
	e := json.NewEncoder(&b)
	e.SetEscapeHTML(false)
	e.SetIndent("", "  ")
	err := e.Encode(v)
	return b.Bytes(), err
}

// --- Descargas ---

func (i *Instalador) deLaWeb(a archivo) string {
	return i.Web + "/descargas/" + url.PathEscape(path.Base(a.Archivo))
}

func fuenteAdmitida(direccion string) bool {
	u, err := url.Parse(direccion)
	return err == nil && u.Scheme == "https" && slices.Contains(fuentes, u.Host)
}

// bajar deja el archivo en su sitio solo si su sha512 es el esperado. Si ya estaba bien, no lo vuelve a bajar.
func (i *Instalador) bajar(ctx context.Context, direccion, destino, sha string) error {
	if huella, tamano := huellaDe(destino); huella == strings.ToLower(sha) {
		i.sumar(tamano)
		return nil
	}
	if err := os.MkdirAll(filepath.Dir(destino), 0o755); err != nil {
		return err
	}
	parcial := destino + ".parcial"
	defer os.Remove(parcial)
	for intento := 1; ; intento++ {
		huella, leidos, err := i.copiar(ctx, direccion, parcial)
		if err == nil && huella == strings.ToLower(sha) {
			return mover(parcial, destino)
		}
		i.sumar(-leidos)
		if ctx.Err() != nil {
			return context.Cause(ctx)
		}
		if intento == 3 {
			if err != nil {
				return errDeRed(err)
			}
			return fallo(filepath.Base(destino) + " no ha superado la verificación y no se ha instalado. Inténtalo de nuevo más tarde.")
		}
		select {
		case <-ctx.Done():
			return context.Cause(ctx)
		case <-time.After(time.Duration(intento) * 2 * time.Second):
		}
	}
}

func (i *Instalador) copiar(ctx context.Context, direccion, destino string) (huella string, leidos int64, err error) {
	cuerpo, err := pedir(ctx, direccion)
	if err != nil {
		return "", 0, err
	}
	defer cuerpo.Close()
	f, err := os.Create(destino)
	if err != nil {
		return "", 0, err
	}
	h := sha512.New()
	leidos, err = io.Copy(io.MultiWriter(f, h, contador(i.sumar)), cuerpo)
	if errCierre := f.Close(); err == nil {
		err = errCierre
	}
	return hex.EncodeToString(h.Sum(nil)), leidos, err
}

func (i *Instalador) leer(ctx context.Context, direccion string, maximo int64) ([]byte, error) {
	cuerpo, err := pedir(ctx, direccion)
	if err != nil {
		return nil, errDeRed(err)
	}
	defer cuerpo.Close()
	datos, err := io.ReadAll(io.LimitReader(cuerpo, maximo))
	if err != nil {
		return nil, errDeRed(err)
	}
	return datos, nil
}

func errDeRed(err error) error {
	var ruta *fs.PathError
	if errors.As(err, &ruta) || errors.Is(err, context.Canceled) {
		return err
	}
	return fallo("No se ha podido completar la descarga. Comprueba la conexión a internet y pulsa Reintentar.")
}

// pedir abre una descarga. Si pasa mucho rato sin llegar nada, la corta.
func pedir(ctx context.Context, direccion string) (io.ReadCloser, error) {
	ctx, cortar := context.WithCancelCause(ctx)
	reloj := time.AfterFunc(espera, func() { cortar(errors.New("sin respuesta")) })
	p, err := http.NewRequestWithContext(ctx, http.MethodGet, direccion, nil)
	if err != nil {
		cortar(nil)
		return nil, err
	}
	p.Header.Set("User-Agent", "CalvosCraft-instalador")
	r, err := http.DefaultClient.Do(p)
	if err != nil {
		cortar(nil)
		return nil, err
	}
	d := &descarga{r.Body, reloj, cortar}
	if r.StatusCode != http.StatusOK {
		d.Close()
		return nil, fmt.Errorf("%s: %s", direccion, r.Status)
	}
	return d, nil
}

type descarga struct {
	io.ReadCloser
	reloj  *time.Timer
	cortar context.CancelCauseFunc
}

func (d *descarga) Read(b []byte) (int, error) {
	d.reloj.Reset(espera)
	return d.ReadCloser.Read(b)
}

func (d *descarga) Close() error {
	d.reloj.Stop()
	d.cortar(nil)
	return d.ReadCloser.Close()
}

type contador func(int64)

func (c contador) Write(b []byte) (int, error) {
	c(int64(len(b)))
	return len(b), nil
}

func (i *Instalador) sumar(n int64) {
	hecho, total := i.bajado.Add(n), i.total.Load()
	if total > 0 {
		archivos := i.archivos.Load()
		i.Avisar(fmt.Sprintf("Descargando %d de %d…", min(i.listos.Load()+1, archivos), archivos), float64(hecho)/float64(total))
	}
}

// --- Archivos ---

// dentro da la ruta en nuestra carpeta; nada puede escribirse fuera de ella.
func (i *Instalador) dentro(relativa string) (string, error) {
	r := filepath.FromSlash(relativa)
	if !filepath.IsLocal(r) {
		return "", fmt.Errorf("ruta no permitida: %s", relativa)
	}
	return filepath.Join(i.Carpeta, r), nil
}

func existe(ruta string) bool {
	_, err := os.Stat(ruta)
	return err == nil
}

func huellaDe(ruta string) (string, int64) {
	f, err := os.Open(ruta)
	if err != nil {
		return "", 0
	}
	defer f.Close()
	h := sha512.New()
	n, err := io.Copy(h, f)
	if err != nil {
		return "", 0
	}
	return hex.EncodeToString(h.Sum(nil)), n
}

// escribir no deja nunca un archivo a medias: escribe al lado y luego cambia el nombre.
func escribir(ruta string, datos []byte) error {
	if err := os.MkdirAll(filepath.Dir(ruta), 0o755); err != nil {
		return err
	}
	parcial := ruta + ".parcial"
	if err := os.WriteFile(parcial, datos, 0o644); err != nil {
		return err
	}
	return mover(parcial, ruta)
}

func mover(de, a string) error {
	if err := os.Rename(de, a); err != nil {
		os.Remove(de)
		return fallo("No se puede actualizar " + filepath.Base(a) + " porque está en uso. Cierra Minecraft y pulsa Reintentar.")
	}
	return nil
}

// webValida admite solo https, salvo para pruebas en el propio ordenador.
func webValida(direccion string) (string, error) {
	u, err := url.Parse(strings.TrimRight(direccion, "/"))
	if err != nil || u.Host == "" || (u.Scheme != "https" && !(u.Scheme == "http" && u.Hostname() == "127.0.0.1")) {
		return "", fallo("Dirección no válida: " + direccion)
	}
	return u.Scheme + "://" + u.Host, nil
}

// mensaje es lo que se le enseña al jugador cuando algo sale mal.
func mensaje(err error) string {
	var f fallo
	if errors.As(err, &f) {
		return string(f)
	}
	return "Se ha producido un error: " + err.Error()
}
