package main

import (
	"context"
	"os"
	"regexp"
	"strings"
	"testing"
)

func (b *banco) espera(que situacion, sinRed bool) Informe {
	b.t.Helper()
	inf := b.Comprobar(context.Background())
	if inf.Situacion != que || inf.SinRed != sinRed {
		b.t.Fatalf("esperaba %d (sin red: %v) y ha salido %+v", que, sinRed, inf)
	}
	return inf
}

func TestComprobar(t *testing.T) {
	b := nuevo(t)
	b.espera(sinInstalar, false)
	b.instala()
	b.espera(correcto, false)

	// Lo que toque el jugador en lo suyo no cuenta como avería.
	b.poner(".calvoscraft/mods/del jugador.jar", "suyo")
	b.poner(".calvoscraft/options.txt", "lang:en_us")
	b.espera(correcto, false)

	for r, texto := range map[string]string{
		".calvoscraft/mods/nuestro-1.jar":                                    "dañado",
		".minecraft/versions/fabric-loader-1-26.3/fabric-loader-1-26.3.json": "",
		".minecraft/launcher_profiles.json":                                  `{"profiles":{}}`,
	} {
		b.poner(r, texto)
		inf := b.espera(porReparar, false)
		if !strings.Contains(strings.Join(inf.Detalles, "\n"), "Falta o está dañado") {
			t.Errorf("%s: los detalles no dicen qué falla: %q", r, inf.Detalles)
		}
		b.instala()
		b.espera(correcto, false)
	}
	if b.lee(".calvoscraft/mods/del jugador.jar") != "suyo" || b.lee(".calvoscraft/options.txt") != "lang:en_us" {
		t.Error("reparar ha tocado algo del jugador")
	}

	b.publicar(map[string]string{"mods/nuestro-2.jar": "dos"})
	b.espera(porActualizar, false)
	b.instala()
	b.espera(correcto, false)

	b.archivos["/descargas/instalador.json"] = []byte(`{"formato":2}`)
	b.espera(programaViejo, false)
	b.archivos = map[string][]byte{}
	b.espera(correcto, true)
	os.Remove(b.ruta(".minecraft/launcher_profiles.json"))
	b.espera(faltaMinecraft, false)
}

func TestSinConexionNiInstalacion(t *testing.T) {
	b := nuevo(t)
	b.archivos = map[string][]byte{}
	b.espera(noSeSabe, true)
}

func TestInstalacionAMedias(t *testing.T) {
	b := nuevo(t)
	b.instala()
	b.publicar(map[string]string{"mods/nuestro-2.jar": "dos"})
	ctx, cancelar := context.WithCancel(context.Background())
	b.LanzadorAbierto = func() bool { cancelar(); return true }
	if b.Instalar(ctx) == nil {
		t.Fatal("tenía que cancelarse")
	}
	b.espera(porActualizar, false)
}

func TestPreparar(t *testing.T) {
	b := nuevo(t)
	b.instala()
	antes := regexp.MustCompile(`"lastUsed": "[^"]*"`).ReplaceAllString(b.lee(".minecraft/launcher_profiles.json"), `"lastUsed": "2020-01-01T00:00:00.000Z"`)
	b.poner(".minecraft/launcher_profiles.json", antes)
	b.LanzadorAbierto = func() bool { return true }
	if b.Preparar() != nil || b.lee(".minecraft/launcher_profiles.json") != antes {
		t.Error("con el lanzador abierto no se tocan sus perfiles")
	}
	b.LanzadorAbierto = func() bool { return false }
	if b.Preparar() != nil || b.lee(".minecraft/launcher_profiles.json") == antes {
		t.Error("tiene que quedar como el último usado")
	}
}

func TestServidor(t *testing.T) {
	b := nuevo(t)
	for dice, espero := range map[string]string{
		`{"enLinea":true,"jugadores":3,"maximo":10}`: "Servidor en línea: 3 de 10 jugadores",
		`{"enLinea":false}`:                          "El servidor no está disponible en este momento",
		`{"enLinea":null}`:                           "",
		`basura`:                                     "",
	} {
		b.archivos["/api/estado"] = []byte(dice)
		if sale := b.Servidor(context.Background()); sale != espero {
			t.Errorf("%s: %q", dice, sale)
		}
	}
}

func TestDesinstalar(t *testing.T) {
	b := nuevo(t)
	b.instala()
	b.poner(".calvoscraft/saves/Mi mundo/level.dat", "partida")
	b.poner(".calvoscraft/mods/del jugador.jar", "suyo")
	b.LanzadorAbierto = func() bool { return true }
	if b.Desinstalar() == nil {
		t.Error("con el lanzador abierto no se puede")
	}
	b.LanzadorAbierto = func() bool { return false }
	if err := b.Desinstalar(); err != nil {
		t.Fatal(err)
	}
	if b.lee(".calvoscraft/saves/Mi mundo/level.dat") != "partida" || b.lee(".calvoscraft/mods/del jugador.jar") != "suyo" {
		t.Error("ha borrado algo del jugador")
	}
	perfiles := b.lee(".minecraft/launcher_profiles.json")
	if strings.Contains(perfiles, "calvoscraft") || !strings.Contains(perfiles, "A & <b>") {
		t.Errorf("perfiles: %s", perfiles)
	}
	for _, r := range []string{".calvoscraft/mods/nuestro-1.jar", ".calvoscraft/configureddefaults", ".calvoscraft/" + copia, ".minecraft/versions/fabric-loader-1-26.3"} {
		if existe(b.ruta(r)) {
			t.Errorf("queda %s", r)
		}
	}
	b.espera(sinInstalar, false)
}

func TestDesinstalarSinRestos(t *testing.T) {
	b := nuevo(t)
	b.instala()
	b.poner(".minecraft/launcher_profiles.json", strings.Replace(b.lee(".minecraft/launcher_profiles.json"), `"name": "A & <b>"`, `"name": "A", "lastVersionId": "fabric-loader-1-26.3"`, 1))
	if err := b.Desinstalar(); err != nil {
		t.Fatal(err)
	}
	if existe(b.Carpeta) {
		t.Error("sin nada del jugador, la carpeta se va entera")
	}
	if !existe(b.ruta(".minecraft/versions/fabric-loader-1-26.3")) {
		t.Error("esa versión la usa otro perfil: no se borra")
	}
}
