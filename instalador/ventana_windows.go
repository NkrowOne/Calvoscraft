package main

import (
	"bytes"
	"context"
	_ "embed"
	"errors"
	"flag"
	"image"
	"image/draw"
	"image/png"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
)

//go:embed recursos/cabecera.png
var cabecera []byte

//go:embed recursos/pie.png
var pie []byte

var (
	user32   = windows.NewLazySystemDLL("user32.dll")
	gdi32    = windows.NewLazySystemDLL("gdi32.dll")
	uxtheme  = windows.NewLazySystemDLL("uxtheme.dll")
	kernel32 = windows.NewLazySystemDLL("kernel32.dll")
	comctl32 = windows.NewLazySystemDLL("comctl32.dll")

	adjustWindowRectEx = user32.NewProc("AdjustWindowRectEx")
	beginPaint         = user32.NewProc("BeginPaint")
	createWindowEx     = user32.NewProc("CreateWindowExW")
	defWindowProc      = user32.NewProc("DefWindowProcW")
	destroyWindow      = user32.NewProc("DestroyWindow")
	dispatchMessage    = user32.NewProc("DispatchMessageW")
	drawFocusRect      = user32.NewProc("DrawFocusRect")
	drawText           = user32.NewProc("DrawTextW")
	endPaint           = user32.NewProc("EndPaint")
	fillRect           = user32.NewProc("FillRect")
	getDpiForSystem    = user32.NewProc("GetDpiForSystem")
	getMessage         = user32.NewProc("GetMessageW")
	getSystemMetrics   = user32.NewProc("GetSystemMetrics")
	invalidateRect     = user32.NewProc("InvalidateRect")
	isDialogMessage    = user32.NewProc("IsDialogMessageW")
	loadCursor         = user32.NewProc("LoadCursorW")
	loadIcon           = user32.NewProc("LoadIconW")
	messageBox         = user32.NewProc("MessageBoxW")
	moveWindow         = user32.NewProc("MoveWindow")
	postMessage        = user32.NewProc("PostMessageW")
	postQuitMessage    = user32.NewProc("PostQuitMessage")
	registerClassEx    = user32.NewProc("RegisterClassExW")
	sendMessage        = user32.NewProc("SendMessageW")
	setFocus           = user32.NewProc("SetFocus")
	setWindowText      = user32.NewProc("SetWindowTextW")
	setTimer           = user32.NewProc("SetTimer")
	killTimer          = user32.NewProc("KillTimer")
	setWindowPos       = user32.NewProc("SetWindowPos")
	showWindow         = user32.NewProc("ShowWindow")
	translateMessage   = user32.NewProc("TranslateMessage")

	createFont        = gdi32.NewProc("CreateFontW")
	createSolidBrush  = gdi32.NewProc("CreateSolidBrush")
	selectObject      = gdi32.NewProc("SelectObject")
	setBkColor        = gdi32.NewProc("SetBkColor")
	setBkMode         = gdi32.NewProc("SetBkMode")
	setStretchBltMode = gdi32.NewProc("SetStretchBltMode")
	setTextColor      = gdi32.NewProc("SetTextColor")
	stretchDIBits     = gdi32.NewProc("StretchDIBits")

	setWindowTheme = uxtheme.NewProc("SetWindowTheme")

	initCommonControlsEx = comctl32.NewProc("InitCommonControlsEx")

	globalMemoryStatusEx = kernel32.NewProc("GlobalMemoryStatusEx")
)

// Medidas a tamaño normal; en pantallas con más densidad se multiplican.
const (
	ancho, alto, altoCabecera, altoPie, altoDetalles = 560, 510, 200, 64, 150
	// Ventana normal con cerrar y minimizar, sin cambiar de tamaño.
	estilo = 0x00C00000 | 0x00080000 | 0x00020000 | 0x02000000
	margen = 32
)

const (
	wmDestroy, wmPaint, wmClose, wmSetFont, wmDrawItem, wmCtlColorStatic, wmCommand = 0x02, 0x0F, 0x10, 0x30, 0x2B, 0x138, 0x111
	wmTimer, wmAvance, wmFin, wmInforme, wmServidor                                 = 0x113, 0x8001, 0x8002, 0x8003, 0x8004
	pbmSetPos, pbmSetRange32, pbmSetBarColor, pbmSetBkColor                         = 0x402, 0x406, 0x409, 0x2001
	idBoton                                                                         = 1 // IDOK: así también responde a Intro
	idDetalles                                                                      = 10
	idQuitar                                                                        = 11
	colorFondo, colorTinta, colorOro, colorOroSombra, colorGris                     = 0xF4F8F7, 0x0E1317, 0x33C9FF, 0x0F95D9, 0xD6CFC9
)

type rect struct{ izquierda, arriba, derecha, abajo int32 }

type clase struct {
	tamano, estilo               uint32
	proc                         uintptr
	extraClase, extraVentana     int32
	modulo, icono, cursor, fondo uintptr
	menu, nombre                 *uint16
	iconoPequeno                 uintptr
}

type pintura struct {
	hdc          uintptr
	borrar       int32
	zona         rect
	restaurar, i int32
	reservado    [32]byte
}

type dibujo struct {
	tipo, id, elemento, accion, estado uint32
	ventana, hdc                       uintptr
	zona                               rect
	datos                              uintptr
}

type mensajeWin struct {
	ventana uintptr
	que     uint32
	w, l    uintptr
	hora    uint32
	x, y    int32
	extra   uint32
}

type fase int

const (
	comprobando fase = iota
	sinMinecraft
	porInstalar // también actualizar y reparar
	trabajando
	listo
	antiguo
	roto
)

type ventana struct {
	hwnd, titulo, texto, barra, boton                uintptr
	servidor, masDetalles, detalles, quitar          uintptr
	fondo, oro, oroSombra, tinta, gris               uintptr
	fuente, fuenteTitulo, fuenteBoton, fuentePequena uintptr
	escala                                           float64
	cabecera, pie                                    *image.RGBA
	rotulo                                           string // del botón
	fase                                             fase
	abierta                                          bool // la zona de detalles
	recien                                           bool // se acaba de instalar
	instalador                                       *Instalador
	cancelar                                         context.CancelFunc

	mu      sync.Mutex // lo que sigue lo escriben otros hilos
	aviso   string
	hecho   float64
	fin     error
	informe Informe
	estado  string
}

var v ventana

func main() {
	runtime.LockOSThread()
	web := flag.String("web", webOficial, "de dónde bajar")
	callado := flag.Bool("callado", false, "instala sin ventana")
	flag.Parse()

	direccion, err := webValida(*web)
	datos := os.Getenv("APPDATA")
	if err == nil && datos == "" {
		err = fallo("No se ha encontrado la carpeta de datos de usuario de Windows (APPDATA).")
	}
	if err != nil {
		avisar(err)
		return
	}
	v.instalador = &Instalador{
		Web: direccion, Minecraft: filepath.Join(datos, ".minecraft"), Carpeta: filepath.Join(datos, ".calvoscraft"),
		Memoria: memoria(), Avisar: v.avance, LanzadorAbierto: lanzadorAbierto,
	}
	if *callado {
		if err := v.instalador.Instalar(context.Background()); err != nil {
			os.Stderr.WriteString(mensaje(err) + "\n")
			os.Exit(1)
		}
		return
	}
	if err := v.abrir(); err != nil {
		avisar(err)
	}
}

func avisar(err error) {
	messageBox.Call(0, uintptr(unsafe.Pointer(utf16(mensaje(err)))), uintptr(unsafe.Pointer(utf16("CalvosCraft"))), 0x30)
}

func (v *ventana) abrir() error {
	var err error
	if v.cabecera, err = abrirImagen(cabecera); err != nil {
		return err
	}
	if v.pie, err = abrirImagen(pie); err != nil {
		return err
	}

	v.escala = 1
	if getDpiForSystem.Find() == nil {
		puntos, _, _ := getDpiForSystem.Call()
		v.escala = float64(puntos) / 96
	}
	controles := [2]uint32{8, 0x20} // barra de progreso
	initCommonControlsEx.Call(uintptr(unsafe.Pointer(&controles)))
	v.fondo, v.oro, v.oroSombra, v.tinta, v.gris = brocha(colorFondo), brocha(colorOro), brocha(colorOroSombra), brocha(colorTinta), brocha(colorGris)
	v.fuente, v.fuenteTitulo, v.fuenteBoton, v.fuentePequena = v.letra(17, 400), v.letra(28, 700), v.letra(18, 700), v.letra(15, 400)

	var modulo windows.Handle
	if err := windows.GetModuleHandleEx(0, nil, &modulo); err != nil {
		return err
	}
	cursor, _, _ := loadCursor.Call(0, 32512)
	dibujoIcono, _, _ := loadIcon.Call(uintptr(modulo), 1)
	c := clase{proc: syscall.NewCallback(recibir), modulo: uintptr(modulo), icono: dibujoIcono, cursor: cursor, fondo: v.fondo, nombre: utf16("CalvosCraft")}
	c.tamano = uint32(unsafe.Sizeof(c))
	if r, _, err := registerClassEx.Call(uintptr(unsafe.Pointer(&c))); r == 0 {
		return err
	}

	// En el centro de la pantalla.
	w, h := v.medida(alto)
	pantallaW, _, _ := getSystemMetrics.Call(0)
	pantallaH, _, _ := getSystemMetrics.Call(1)
	r, _, err := createWindowEx.Call(0, uintptr(unsafe.Pointer(utf16("CalvosCraft"))), uintptr(unsafe.Pointer(utf16("CalvosCraft"))), estilo, uintptr((int32(pantallaW)-w)/2), uintptr((int32(pantallaH)-h)/2), uintptr(w), uintptr(h), 0, 0, uintptr(modulo), 0)
	if r == 0 {
		return err
	}
	v.hwnd = r
	v.titulo = v.control("STATIC", "", 0x80, margen, altoCabecera+20, ancho-2*margen, 38, 0, v.fuenteTitulo)
	v.texto = v.control("STATIC", "", 0x80, margen, altoCabecera+62, ancho-2*margen, 68, 0, v.fuente)
	v.barra = v.control("msctls_progress32", "", 0, margen, altoCabecera+110, ancho-2*margen, 18, 0, 0)
	setWindowTheme.Call(v.barra, uintptr(unsafe.Pointer(utf16(""))), uintptr(unsafe.Pointer(utf16("")))) // sin el verde de Windows: con nuestros colores
	sendMessage.Call(v.barra, pbmSetBarColor, 0, colorOro)
	sendMessage.Call(v.barra, pbmSetBkColor, 0, colorGris)
	sendMessage.Call(v.barra, pbmSetRange32, 0, 1000)
	v.boton = v.control("BUTTON", "", 0x0B|0x10000, margen, altoCabecera+146, 240, 48, idBoton, v.fuenteBoton)
	v.servidor = v.control("STATIC", "", 0x80, margen, altoCabecera+208, 380, 22, 0, v.fuentePequena)
	v.masDetalles = v.control("BUTTON", "Detalles", 0x0B|0x10000, ancho-margen-120, altoCabecera+204, 120, 26, idDetalles, v.fuentePequena)
	v.detalles = v.control("EDIT", "", 0x00200000|0x0004|0x0040|0x0800, margen, alto-altoPie-4, ancho-2*margen, altoDetalles-44, 0, v.fuentePequena)
	v.quitar = v.control("BUTTON", "Desinstalar", 0x0B|0x10000, ancho-margen-120, alto-altoPie+altoDetalles-40, 120, 26, idQuitar, v.fuentePequena)
	showWindow.Call(v.detalles, 0)
	showWindow.Call(v.quitar, 0)

	v.comprobar()
	go v.mirarServidor()
	showWindow.Call(v.hwnd, 5)

	var m mensajeWin
	for {
		r, _, _ := getMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			return nil
		}
		if es, _, _ := isDialogMessage.Call(v.hwnd, uintptr(unsafe.Pointer(&m))); es == 0 {
			translateMessage.Call(uintptr(unsafe.Pointer(&m)))
			dispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
		}
	}
}

func (v *ventana) cambiar(f fase, titulo, texto, boton string) {
	v.fase, v.rotulo = f, boton
	setWindowText.Call(v.titulo, uintptr(unsafe.Pointer(utf16(titulo))))
	setWindowText.Call(v.texto, uintptr(unsafe.Pointer(utf16(texto))))
	setWindowText.Call(v.boton, uintptr(unsafe.Pointer(utf16(boton))))
	// Con la barra a la vista, el texto se encoge para no taparla.
	ver, altoTexto := uintptr(0), 68
	if f == trabajando {
		ver, altoTexto = 5, 44
	}
	moveWindow.Call(v.texto, uintptr(v.px(margen)), uintptr(v.px(altoCabecera+62)), uintptr(v.px(ancho-2*margen)), uintptr(v.px(altoTexto)), 1)
	showWindow.Call(v.barra, ver)
	invalidateRect.Call(v.boton, 0, 1)
	setFocus.Call(v.boton)
	v.verQuitar()
}

// verQuitar enseña «Desinstalar» solo con los detalles abiertos y si hay algo instalado.
func (v *ventana) verQuitar() {
	ver := uintptr(0)
	if v.abierta && v.fase != trabajando && v.fase != comprobando && existe(filepath.Join(v.instalador.Carpeta, recuerdo)) {
		ver = 5
	}
	showWindow.Call(v.quitar, ver)
}

func (v *ventana) desinstalar() {
	pregunta := "Se quitarán los archivos de CalvosCraft y su perfil del lanzador.\nTus partidas, capturas y ajustes se conservan.\n\n¿Quieres continuar?"
	if r, _, _ := messageBox.Call(v.hwnd, uintptr(unsafe.Pointer(utf16(pregunta))), uintptr(unsafe.Pointer(utf16("Desinstalar CalvosCraft"))), 0x24|0x100); r != 6 {
		return
	}
	if err := v.instalador.Desinstalar(); err != nil {
		messageBox.Call(v.hwnd, uintptr(unsafe.Pointer(utf16(mensaje(err)))), uintptr(unsafe.Pointer(utf16("Desinstalar CalvosCraft"))), 0x30)
	}
	v.comprobar()
}

// comprobar mira en qué punto está la instalación. Al acabar llega wmInforme.
func (v *ventana) comprobar() {
	v.cambiar(comprobando, "CalvosCraft", "Comprobando la instalación…", "Un momento")
	go func() {
		inf := v.instalador.Comprobar(context.Background())
		v.mu.Lock()
		v.informe = inf
		v.mu.Unlock()
		postMessage.Call(v.hwnd, wmInforme, 0, 0)
	}()
}

// presentar enseña el resultado de la comprobación, con el botón que toca.
func (v *ventana) presentar() {
	v.mu.Lock()
	inf := v.informe
	v.mu.Unlock()
	setWindowText.Call(v.detalles, uintptr(unsafe.Pointer(utf16(strings.Join(inf.Detalles, "\r\n")))))
	recien := v.recien
	v.recien = false
	switch inf.Situacion {
	case faltaMinecraft:
		v.cambiar(sinMinecraft, "Primero, Minecraft", "Instala el lanzador oficial y ábrelo una vez con tu cuenta. Esta ventana continuará sola cuando esté listo.", "Descargar Minecraft")
		setTimer.Call(v.hwnd, 1, 2000, 0)
	case sinInstalar:
		v.cambiar(porInstalar, "Instalación de CalvosCraft", "Añade chat de voz, mapa y mejor rendimiento. Tus partidas y tu Minecraft habitual no se modifican.", "Instalar")
	case porActualizar:
		v.cambiar(porInstalar, "Actualización disponible", "Hay una versión más reciente de CalvosCraft. Tus partidas y ajustes se conservan.", "Actualizar")
	case porReparar:
		v.cambiar(porInstalar, "Es necesario reparar", "Faltan archivos o están dañados. La reparación solo descarga lo necesario y conserva tus partidas y ajustes.", "Reparar")
	case programaViejo:
		v.cambiar(antiguo, "Nueva versión del programa", "Descarga la versión actual de este programa para continuar.", "Descargar")
	case noSeSabe:
		v.cambiar(roto, "Sin conexión", "No se ha podido contactar con CalvosCraft. Comprueba la conexión a internet y pulsa Reintentar.", "Reintentar")
	case correcto:
		titulo, texto := "Todo a punto", "Se abrirá el lanzador de Minecraft con el perfil CalvosCraft. Pulsa Jugar también allí."
		if recien {
			titulo = "Instalación completada"
		}
		if inf.SinRed {
			texto = "No hay conexión, así que no se ha comprobado si existe una versión más reciente."
		}
		if lanzador() == nil {
			v.cambiar(listo, titulo, "Abre el lanzador de Minecraft, selecciona el perfil CalvosCraft y pulsa Jugar.", "Finalizar")
		} else {
			v.cambiar(listo, titulo, texto, "Jugar")
		}
	}
}

// pulsar es lo que hace el botón en cada momento.
func (v *ventana) pulsar() {
	switch v.fase {
	case sinMinecraft:
		abrirWeb("https://www.minecraft.net/download")
	case antiguo:
		abrirWeb(webOficial + "/#modpack")
	case roto:
		v.comprobar()
		go v.mirarServidor()
	case porInstalar:
		ctx, cancelar := context.WithCancel(context.Background())
		v.cancelar = cancelar
		v.instalador.total.Store(0)
		v.instalador.bajado.Store(0)
		sendMessage.Call(v.barra, pbmSetPos, 0, 0)
		v.cambiar(trabajando, "Instalando", "", "Cancelar")
		go func() {
			err := v.instalador.Instalar(ctx)
			v.mu.Lock()
			v.fin = err
			v.mu.Unlock()
			postMessage.Call(v.hwnd, wmFin, 0, 0)
		}()
	case trabajando:
		v.cancelar()
	case listo:
		if err := v.instalador.Preparar(); err != nil {
			v.comprobar()
			return
		}
		abrirLanzador()
		destroyWindow.Call(v.hwnd)
	}
}

// desplegar abre o cierra los detalles: la ventana crece por debajo.
func (v *ventana) desplegar() {
	v.abierta = !v.abierta
	h, ver := alto, uintptr(0)
	if v.abierta {
		h, ver = alto+altoDetalles, 5
	}
	w, total := v.medida(h)
	setWindowPos.Call(v.hwnd, 0, 0, 0, uintptr(w), uintptr(total), 0x0002|0x0004)
	showWindow.Call(v.detalles, ver)
	v.verQuitar()
	invalidateRect.Call(v.hwnd, 0, 1)
}

// medida es el tamaño por fuera de una ventana con h de alto por dentro.
func (v *ventana) medida(h int) (int32, int32) {
	z := rect{0, 0, v.px(ancho), v.px(h)}
	adjustWindowRectEx.Call(uintptr(unsafe.Pointer(&z)), estilo, 0, 0)
	return z.derecha - z.izquierda, z.abajo - z.arriba
}

func (v *ventana) mirarServidor() {
	dice := v.instalador.Servidor(context.Background())
	v.mu.Lock()
	v.estado = dice
	v.mu.Unlock()
	postMessage.Call(v.hwnd, wmServidor, 0, 0)
}

// avance lo llama la instalación desde otro hilo.
func (v *ventana) avance(texto string, hecho float64) {
	v.mu.Lock()
	cambia := texto != v.aviso || int(hecho*1000) != int(v.hecho*1000)
	v.aviso, v.hecho = texto, hecho
	v.mu.Unlock()
	if cambia && v.hwnd != 0 {
		postMessage.Call(v.hwnd, wmAvance, 0, 0)
	}
}

func (v *ventana) terminar() {
	v.mu.Lock()
	err := v.fin
	v.mu.Unlock()
	switch {
	case err == nil:
		// Se vuelve a comprobar todo: «completada» solo sale si de verdad está bien.
		v.recien = true
		v.comprobar()
	case errors.Is(err, context.Canceled):
		v.cambiar(porInstalar, "Instalación cancelada", "Puedes reanudarla cuando quieras. Los archivos ya descargados se conservan.", "Reanudar")
	default:
		v.cambiar(porInstalar, "Instalación no completada", mensaje(err)+"\nSoporte: calvos.gg/invite/p2eg-x", "Reintentar")
	}
}

func recibir(hwnd, que, w, l uintptr) uintptr {
	switch que {
	case wmPaint:
		v.pintar(hwnd)
		return 0
	case wmDrawItem:
		v.pintarBoton((*dibujo)(puntero(l)))
		return 1
	case wmCtlColorStatic:
		setTextColor.Call(w, colorTinta)
		setBkColor.Call(w, colorFondo)
		return v.fondo
	case wmCommand:
		switch w & 0xFFFF {
		case idBoton:
			v.pulsar()
			return 0
		case idDetalles:
			v.desplegar()
			return 0
		case idQuitar:
			v.desinstalar()
			return 0
		}
	case wmTimer:
		if v.fase == sinMinecraft && len(v.instalador.perfiles()) > 0 {
			killTimer.Call(hwnd, 1)
			v.comprobar()
		}
		return 0
	case wmInforme:
		v.presentar()
		return 0
	case wmServidor:
		v.mu.Lock()
		dice := v.estado
		v.mu.Unlock()
		setWindowText.Call(v.servidor, uintptr(unsafe.Pointer(utf16(dice))))
		return 0
	case wmAvance:
		v.mu.Lock()
		texto, hecho := v.aviso, v.hecho
		v.mu.Unlock()
		if v.fase == trabajando {
			setWindowText.Call(v.texto, uintptr(unsafe.Pointer(utf16(texto))))
			sendMessage.Call(v.barra, pbmSetPos, uintptr(min(1000, int(hecho*1000))), 0)
		}
		return 0
	case wmFin:
		v.terminar()
		return 0
	case wmDestroy:
		if v.cancelar != nil {
			v.cancelar()
		}
		postQuitMessage.Call(0)
		return 0
	}
	r, _, _ := defWindowProc.Call(hwnd, que, w, l)
	return r
}

func (v *ventana) pintar(hwnd uintptr) {
	var p pintura
	hdc, _, _ := beginPaint.Call(hwnd, uintptr(unsafe.Pointer(&p)))
	defer endPaint.Call(hwnd, uintptr(unsafe.Pointer(&p)))
	setStretchBltMode.Call(hdc, 4) // la mejor calidad al reducir
	v.pintarImagen(hdc, v.cabecera, 0, altoCabecera)
	y := alto - altoPie
	if v.abierta {
		y += altoDetalles
	}
	v.pintarImagen(hdc, v.pie, y, altoPie)
	linea := rect{0, v.px(altoCabecera), v.px(ancho), v.px(altoCabecera + 4)}
	fillRect.Call(hdc, uintptr(unsafe.Pointer(&linea)), v.tinta)
}

// pintarImagen ocupa todo el ancho de la ventana.
func (v *ventana) pintarImagen(hdc uintptr, img *image.RGBA, y, h int) {
	b := img.Bounds()
	// BITMAPINFO de 32 bits, de arriba abajo, con dónde está cada color.
	datos := [13]uint32{40, uint32(b.Dx()), uint32(-int32(b.Dy())), 1 | 32<<16, 3, 0, 0, 0, 0, 0, 0xFF, 0xFF00, 0xFF0000}
	stretchDIBits.Call(hdc, 0, uintptr(v.px(y)), uintptr(v.px(ancho)), uintptr(v.px(h)), 0, 0, uintptr(b.Dx()), uintptr(b.Dy()), uintptr(unsafe.Pointer(&img.Pix[0])), uintptr(unsafe.Pointer(&datos)), 0, 0x00CC0020)
}

func abrirImagen(datos []byte) (*image.RGBA, error) {
	img, err := png.Decode(bytes.NewReader(datos))
	if err != nil {
		return nil, err
	}
	sal := image.NewRGBA(img.Bounds())
	draw.Draw(sal, img.Bounds(), img, image.Point{}, draw.Src)
	return sal, nil
}

// pintarBoton lo dibuja con el canto de los botones del juego.
func (v *ventana) pintarBoton(d *dibujo) {
	if d.id != idBoton {
		v.pintarEnlace(d)
		return
	}
	z, borde, canto := d.zona, v.px(3), v.px(5)
	hundido := d.estado&1 != 0
	caja := func(z rect, b uintptr) { fillRect.Call(d.hdc, uintptr(unsafe.Pointer(&z)), b) }
	cara, sombra := v.oro, v.oroSombra
	if v.fase == trabajando || v.fase == comprobando {
		cara, sombra = v.gris, v.tinta
	}
	caja(z, v.tinta)
	z = rect{z.izquierda + borde, z.arriba + borde, z.derecha - borde, z.abajo - borde}
	caja(z, sombra)
	if hundido {
		z.arriba += canto
	} else {
		z.abajo -= canto
	}
	caja(z, cara)
	selectObject.Call(d.hdc, v.fuenteBoton)
	setBkMode.Call(d.hdc, 1)
	setTextColor.Call(d.hdc, colorTinta)
	texto, _ := windows.UTF16FromString(v.rotulo)
	drawText.Call(d.hdc, uintptr(unsafe.Pointer(&texto[0])), uintptr(len(texto)-1), uintptr(unsafe.Pointer(&z)), 0x25)
	if d.estado&0x10 != 0 && d.estado&0x200 == 0 {
		foco := rect{z.izquierda + borde, z.arriba + borde, z.derecha - borde, z.abajo - borde}
		drawFocusRect.Call(d.hdc, uintptr(unsafe.Pointer(&foco)))
	}
}

// pintarEnlace dibuja los dos botones pequeños: ver los detalles y desinstalar.
func (v *ventana) pintarEnlace(d *dibujo) {
	fillRect.Call(d.hdc, uintptr(unsafe.Pointer(&d.zona)), v.fondo)
	selectObject.Call(d.hdc, v.fuentePequena)
	setBkMode.Call(d.hdc, 1)
	setTextColor.Call(d.hdc, colorTinta)
	rotulo := "Ver detalles"
	if d.id == idQuitar {
		rotulo = "Desinstalar"
	} else if v.abierta {
		rotulo = "Ocultar detalles"
	}
	texto, _ := windows.UTF16FromString(rotulo)
	drawText.Call(d.hdc, uintptr(unsafe.Pointer(&texto[0])), uintptr(len(texto)-1), uintptr(unsafe.Pointer(&d.zona)), 0x26)
	if d.estado&0x10 != 0 && d.estado&0x200 == 0 {
		drawFocusRect.Call(d.hdc, uintptr(unsafe.Pointer(&d.zona)))
	}
}

// --- Minecraft en este Windows ---

func lanzadorAbierto() bool {
	foto, err := windows.CreateToolhelp32Snapshot(windows.TH32CS_SNAPPROCESS, 0)
	if err != nil {
		return false
	}
	defer windows.CloseHandle(foto)
	p := windows.ProcessEntry32{Size: uint32(unsafe.Sizeof(windows.ProcessEntry32{}))}
	for err = windows.Process32First(foto, &p); err == nil; err = windows.Process32Next(foto, &p) {
		n := windows.UTF16ToString(p.ExeFile[:])
		if strings.EqualFold(n, "MinecraftLauncher.exe") || strings.EqualFold(n, "Minecraft.exe") {
			return true
		}
	}
	return false
}

// lanzador dice cómo abrirlo: el clásico o el de la tienda de Microsoft. nil si no se encuentra.
func lanzador() []string {
	for _, p := range []string{os.Getenv("ProgramFiles(x86)"), os.Getenv("ProgramFiles")} {
		if exe := filepath.Join(p, "Minecraft Launcher", "MinecraftLauncher.exe"); p != "" && existe(exe) {
			return []string{exe, ""}
		}
	}
	const tienda = "Microsoft.4297127D64EC6_8wekyb3d8bbwe"
	if existe(filepath.Join(os.Getenv("LOCALAPPDATA"), "Packages", tienda)) {
		return []string{"explorer.exe", `shell:AppsFolder\` + tienda + "!Minecraft"}
	}
	return nil
}

func abrirLanzador() {
	if l := lanzador(); l != nil {
		windows.ShellExecute(0, utf16("open"), utf16(l[0]), utf16(l[1]), nil, windows.SW_SHOWNORMAL)
	}
}

func abrirWeb(direccion string) {
	windows.ShellExecute(0, utf16("open"), utf16(direccion), nil, nil, windows.SW_SHOWNORMAL)
}

func memoria() uint64 {
	var m struct {
		tamano, uso                                                uint32
		total, libre, paginaTotal, paginaLibre, virtual, vLibre, x uint64
	}
	m.tamano = uint32(unsafe.Sizeof(m))
	globalMemoryStatusEx.Call(uintptr(unsafe.Pointer(&m)))
	return m.total
}

// --- Ayudas ---

func (v *ventana) px(n int) int32 { return int32(float64(n)*v.escala + 0.5) }

func (v *ventana) letra(tamano, peso int) uintptr {
	r, _, _ := createFont.Call(uintptr(-v.px(tamano)), 0, 0, 0, uintptr(peso), 0, 0, 0, 1, 0, 0, 5, 0, uintptr(unsafe.Pointer(utf16("Segoe UI"))))
	return r
}

func (v *ventana) control(tipo, texto string, estilo uintptr, x, y, w, h, id int, fuente uintptr) uintptr {
	r, _, _ := createWindowEx.Call(0, uintptr(unsafe.Pointer(utf16(tipo))), uintptr(unsafe.Pointer(utf16(texto))), 0x50000000|estilo, uintptr(v.px(x)), uintptr(v.px(y)), uintptr(v.px(w)), uintptr(v.px(h)), v.hwnd, uintptr(id), 0, 0)
	if fuente != 0 {
		sendMessage.Call(r, wmSetFont, fuente, 1)
	}
	return r
}

func brocha(color uintptr) uintptr {
	r, _, _ := createSolidBrush.Call(color)
	return r
}

// utf16 pasa un texto a Windows. Conviértelo a uintptr en la propia llamada, para que siga vivo mientras dura.
func utf16(t string) *uint16 {
	p, _ := windows.UTF16PtrFromString(t)
	return p
}

// puntero convierte lo que manda Windows en un mensaje.
func puntero(l uintptr) unsafe.Pointer { return *(*unsafe.Pointer)(unsafe.Pointer(&l)) }
