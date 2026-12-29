package main

import (
	"archive/zip"
	"bytes"
	"context"
	"crypto/sha512"
	"encoding/hex"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
)

func huella(b []byte) string { h := sha512.Sum512(b); return hex.EncodeToString(h[:]) }

// banco es una web de mentira y una carpeta de jugador recién estrenada.
type banco struct {
	*Instalador
	t        *testing.T
	archivos map[string][]byte
	pedidos  atomic.Int32
}

func nuevo(t *testing.T) *banco {
	b := &banco{t: t, archivos: map[string][]byte{}}
	s := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		b.pedidos.Add(1)
		if d, hay := b.archivos[r.URL.Path]; hay {
			w.Write(d)
		} else {
			http.NotFound(w, r)
		}
	}))
	t.Cleanup(s.Close)
	casa := t.TempDir()
	b.Instalador = &Instalador{
		Web: s.URL, Minecraft: filepath.Join(casa, ".minecraft"), Carpeta: filepath.Join(casa, ".calvoscraft"), Memoria: 16 << 30,
		Avisar: func(string, float64) {}, LanzadorAbierto: func() bool { return false },
	}
	b.poner(".minecraft/launcher_profiles.json", `{"profiles":{"mio":{"name":"A & <b>","n":1234567890123456789}},"version":3}`)
	b.publicar(map[string]string{"mods/nuestro-1.jar": "uno", "configureddefaults/options.txt": "lang:es_es"})
	return b
}

func (b *banco) ruta(r string) string {
	return filepath.Join(filepath.Dir(b.Minecraft), filepath.FromSlash(r))
}

func (b *banco) poner(r, texto string) {
	b.t.Helper()
	if err := escribir(b.ruta(r), []byte(texto)); err != nil {
		b.t.Fatal(err)
	}
}

func (b *banco) lee(r string) string {
	d, _ := os.ReadFile(b.ruta(r))
	return string(d)
}

// publicar crea un modpack con esos archivos dentro.
func (b *banco) publicar(dentro map[string]string) {
	var z bytes.Buffer
	w := zip.NewWriter(&z)
	f, _ := w.Create("modrinth.index.json")
	f.Write([]byte(`{"files":[]}`))
	for n, t := range dentro {
		f, _ := w.Create("overrides/" + n)
		f.Write([]byte(t))
	}
	w.Close()
	fabric := []byte(`{"id":"fabric-loader-1-26.3"}`)
	b.archivos["/descargas/P.mrpack"], b.archivos["/descargas/fabric-loader-1-26.3.json"] = z.Bytes(), fabric
	b.archivos["/descargas/instalador.json"], _ = json.Marshal(receta{1, archivo{"P.mrpack", huella(z.Bytes()), int64(z.Len())}, archivo{"fabric-loader-1-26.3.json", huella(fabric), int64(len(fabric))}})
}

func (b *banco) instala() {
	b.t.Helper()
	if err := b.Instalar(context.Background()); err != nil {
		b.t.Fatal(err)
	}
}

func TestInstalaSinTocarLoDemas(t *testing.T) {
	b := nuevo(t)
	antes := b.lee(".minecraft/launcher_profiles.json")
	b.instala()
	perfiles := b.lee(".minecraft/launcher_profiles.json")
	for _, trozo := range []string{`"A & <b>"`, "1234567890123456789", `"version": 3`, `"lastVersionId": "fabric-loader-1-26.3"`, "-Xmx4G"} {
		if !strings.Contains(perfiles, trozo) {
			t.Errorf("falta %s en %s", trozo, perfiles)
		}
	}
	if b.lee(".calvoscraft/mods/nuestro-1.jar") != "uno" || b.lee(".minecraft/versions/fabric-loader-1-26.3/fabric-loader-1-26.3.json") == "" {
		t.Error("faltan archivos")
	}
	b.instala()
	if b.lee(".minecraft/launcher_profiles.json.antes-de-calvoscraft") != antes {
		t.Error("la copia tiene que ser la de antes de la primera vez")
	}
}

func TestActualizar(t *testing.T) {
	b := nuevo(t)
	b.instala()
	b.poner(".calvoscraft/mods/del jugador.jar", "suyo")
	perfiles := strings.Replace(b.lee(".minecraft/launcher_profiles.json"), "-Xmx4G", "-Xmx9G", 1)
	b.poner(".minecraft/launcher_profiles.json", "\ufeff"+perfiles)
	b.publicar(map[string]string{"mods/nuestro 2.jar": "dos"})
	b.instala()
	if b.lee(".calvoscraft/mods/nuestro-1.jar") != "" || b.lee(".calvoscraft/mods/nuestro 2.jar") != "dos" || b.lee(".calvoscraft/mods/del jugador.jar") != "suyo" {
		t.Error("tiene que quitar el mod viejo, poner el nuevo y respetar el del jugador")
	}
	if !strings.Contains(b.lee(".minecraft/launcher_profiles.json"), "-Xmx9G") {
		t.Error("ha pisado la memoria que eligió el jugador")
	}
	b.publicar(map[string]string{})
	b.instala()
	if b.lee(".calvoscraft/mods/nuestro 2.jar") != "" {
		t.Error("un mod viejo con espacios en el nombre también se quita")
	}
}

func TestDescargas(t *testing.T) {
	b := nuevo(t)
	b.archivos["/bueno"] = []byte("bueno")
	destino := b.ruta(".calvoscraft/mods/a.jar")
	ctx := context.Background()
	if err := b.bajar(ctx, b.Web+"/bueno", destino, huella([]byte("bueno"))); err != nil {
		t.Fatal(err)
	}
	antes := b.pedidos.Load()
	if err := b.bajar(ctx, b.Web+"/bueno", destino, huella([]byte("bueno"))); err != nil || b.pedidos.Load() != antes {
		t.Error("lo que ya está bien no se vuelve a bajar")
	}
	corto, cancelar := context.WithCancel(ctx)
	go cancelar()
	if err := b.bajar(corto, b.Web+"/bueno", destino, huella([]byte("otro"))); !errors.Is(err, context.Canceled) {
		t.Errorf("cancelar: %v", err)
	}
}

func TestDescargaCambiada(t *testing.T) {
	t.Parallel()
	b := nuevo(t)
	b.archivos["/malo"] = []byte("cambiado")
	destino := b.ruta(".calvoscraft/mods/a.jar")
	if err := b.bajar(context.Background(), b.Web+"/malo", destino, huella([]byte("original"))); err == nil || existe(destino) || existe(destino+".parcial") {
		t.Errorf("una descarga que no coincide no se deja en ningún sitio: %v", err)
	}
	if b.bajado.Load() != 0 {
		t.Error("lo que falla no cuenta como descargado")
	}
}

func TestNadaSaleDeSuCarpeta(t *testing.T) {
	b := nuevo(t)
	for _, mala := range []string{"../fuera.jar", "mods/../../fuera.jar", "/fuera.jar"} {
		b.publicar(map[string]string{mala: "x"})
		if b.Instalar(context.Background()) == nil {
			t.Errorf("ha admitido %s", mala)
		}
	}
	if existe(b.ruta("fuera.jar")) {
		t.Error("se ha escrito fuera")
	}
	for _, mala := range []string{"http://cdn.modrinth.com/a", "https://otra.web/a", "https://cdn.modrinth.com.malo.es/a"} {
		if fuenteAdmitida(mala) {
			t.Errorf("ha admitido %s", mala)
		}
	}
	for d, bien := range map[string]bool{webOficial: true, "http://127.0.0.1:80": true, "http://otra.es": false, "ftp://a": false, "": false} {
		if _, err := webValida(d); (err == nil) != bien {
			t.Errorf("web %q", d)
		}
	}
}

func TestAvisosClaros(t *testing.T) {
	b := nuevo(t)
	b.archivos["/descargas/instalador.json"] = []byte(`{"formato":2}`)
	if err := b.Instalar(context.Background()); err == nil || !strings.Contains(mensaje(err), "ya no es la versión actual") {
		t.Errorf("formato nuevo: %v", err)
	}
	os.Remove(b.ruta(".minecraft/launcher_profiles.json"))
	if err := b.Instalar(context.Background()); !errors.Is(err, errSinLanzador) {
		t.Errorf("sin lanzador: %v", err)
	}
}
