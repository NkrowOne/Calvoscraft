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
	ancho, alto, altoCabecera, altoPie = 560, 484, 200, 64
	margen                             = 32
)

const (
	wmDestroy, wmPaint, wmClose, wmSetFont, wmDrawItem, wmCtlColorStatic, wmCommand = 0x02, 0x0F, 0x10, 0x30, 0x2B, 0x138, 0x111
	wmAvance, wmFin                                                                 = 0x8001, 0x8002
	pbmSetPos, pbmSetRange32, pbmSetBarColor, pbmSetBkColor                         = 0x402, 0x406, 0x409, 0x2001
	idBoton                                                                         = 1 // IDOK: así también responde a Intro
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
	inicio fase = iota
	trabajando
	listo
	roto
)

type ventana struct {
	hwnd, titulo, texto, barra, boton  uintptr
	fondo, oro, oroSombra, tinta, gris uintptr
	fuente, fuenteTitulo, fuenteBoton  uintptr
	escala                             float64
	cabecera, pie                      *image.RGBA
	rotulo                             string // del botón
	fase                               fase
	instalador                         *Instalador
	cancelar                           context.CancelFunc

	mu    sync.Mutex // lo que sigue lo escribe la instalación
	aviso string
	hecho float64
	fin   error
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
	v.fuente, v.fuenteTitulo, v.fuenteBoton = v.letra(17, 400), v.letra(28, 700), v.letra(18, 700)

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

	// Ventana normal con cerrar y minimizar, sin cambiar de tamaño, en el centro de la pantalla.
	const estilo = 0x00C00000 | 0x00080000 | 0x00020000 | 0x02000000
	z := rect{0, 0, v.px(ancho), v.px(alto)}
	adjustWindowRectEx.Call(uintptr(unsafe.Pointer(&z)), estilo, 0, 0)
	w, h := z.derecha-z.izquierda, z.abajo-z.arriba
	pantallaW, _, _ := getSystemMetrics.Call(0)
	pantallaH, _, _ := getSystemMetrics.Call(1)
	r, _, err := createWindowEx.Call(0, uintptr(unsafe.Pointer(utf16("CalvosCraft"))), uintptr(unsafe.Pointer(utf16("CalvosCraft"))), estilo, uintptr((int32(pantallaW)-w)/2), uintptr((int32(pantallaH)-h)/2), uintptr(w), uintptr(h), 0, 0, uintptr(modulo), 0)
	if r == 0 {
		return err
	}
	v.hwnd = r
	v.titulo = v.control("STATIC", "", 0x80, margen, altoCabecera+20, ancho-2*margen, 38, 0, v.fuenteTitulo)
	v.texto = v.control("STATIC", "", 0x80, margen, altoCabecera+62, ancho-2*margen, 68, 0, v.fuente)
	v.barra = v.control("msctls_progress32", "", 0, margen, altoCabecera+112, ancho-2*margen, 18, 0, 0)
	setWindowTheme.Call(v.barra, uintptr(unsafe.Pointer(utf16(""))), uintptr(unsafe.Pointer(utf16("")))) // sin el verde de Windows: con nuestros colores
	sendMessage.Call(v.barra, pbmSetBarColor, 0, colorOro)
	sendMessage.Call(v.barra, pbmSetBkColor, 0, colorGris)
	sendMessage.Call(v.barra, pbmSetRange32, 0, 1000)
	v.boton = v.control("BUTTON", "", 0x0B|0x10000, margen, altoCabecera+152, 240, 48, idBoton, v.fuenteBoton)

	v.cambiar(inicio, "Instalación de CalvosCraft", "Paquete oficial de mods: chat de voz, mapa y mejor rendimiento. Se instala en una carpeta propia y no modifica tus partidas ni otras instalaciones.", "Instalar")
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
}

// pulsar es lo que hace el botón en cada momento.
func (v *ventana) pulsar() {
	switch v.fase {
	case inicio, roto:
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
		abrirLanzador()
		destroyWindow.Call(v.hwnd)
	}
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
		boton := "Abrir Minecraft"
		if lanzador() == nil {
			boton = "Finalizar"
		}
		v.cambiar(listo, "Instalación completada", "Selecciona el perfil CalvosCraft en el lanzador, junto al botón Jugar. El servidor ya figura en la lista Multijugador.", boton)
	case errors.Is(err, context.Canceled):
		v.cambiar(inicio, "Instalación cancelada", "Puedes reanudarla cuando quieras. Los archivos ya descargados se conservan.", "Instalar")
	default:
		v.cambiar(roto, "Instalación no completada", mensaje(err)+"\nSoporte: discord.gg/Calvos", "Reintentar")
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
		if w&0xFFFF == idBoton {
			v.pulsar()
			return 0
		}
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
	v.pintarImagen(hdc, v.pie, alto-altoPie, altoPie)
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
	z, borde, canto := d.zona, v.px(3), v.px(5)
	hundido := d.estado&1 != 0
	caja := func(z rect, b uintptr) { fillRect.Call(d.hdc, uintptr(unsafe.Pointer(&z)), b) }
	cara, sombra := v.oro, v.oroSombra
	if v.fase == trabajando {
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
