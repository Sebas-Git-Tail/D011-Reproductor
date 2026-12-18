#include "ventana.h"

#include "colores.h"
#include "controles.h"
#include "dialogos.h"
#include "etiquetas.h"
#include "interfaz.h"
#include "introdoll.h"

#include <QAbstractItemModel>
#include <QApplication>
#include <QAudioBufferOutput>
#include <QAudioOutput>
#include <QCloseEvent>
#include <QDesktopServices>
#include <QDialog>
#include <QDir>
#include <QDragEnterEvent>
#include <QDropEvent>
#include <QFileDialog>
#include <QFileInfo>
#include <QFontMetrics>
#include <QHeaderView>
#include <QLabel>
#include <QLayout>
#include <QLineEdit>
#include <QListWidget>
#include <QMediaMetaData>
#include <QMenu>
#include <QMessageBox>
#include <QMimeData>
#include <QPainter>
#include <QPushButton>
#include <QRandomGenerator>
#include <QScreen>
#include <QShortcut>
#include <QSlider>
#include <QSplitter>
#include <QStackedWidget>
#include <QStandardPaths>
#include <QThread>
#include <QTreeWidget>
#include <QUrl>
#include <QtAudio>

#include <algorithm>

#ifdef Q_OS_WIN
#include <windows.h>
#endif

#ifndef D011_VERSION
#define D011_VERSION "0.0.0"
#endif

const char *const VERSION_D011 = D011_VERSION;
const QStringList REPETIR = {QStringLiteral("no"), QStringLiteral("todo"), QStringLiteral("uno")};

namespace {
constexpr int ROL_RUTA = Qt::UserRole;
constexpr int ROL_ACTUAL = Qt::UserRole + 1;
}  // namespace

// El texto del «Acerca de» (el mismo que en Android); lo pidieron en el Discord el 29/11
const QString CREDITOS = QStringLiteral(
    "Este es un proyecto creado únicamente por diversión; el personaje y las imágenes son "
    "propiedad de sus respectivos artistas:\n\n"
    "Logo: Glitch Productions\n"
    "Imagen de interfaz: dummblyx\n"
    "Ícono: pin de destructorrobo\n\n"
    "*Nota: no tenemos nada que ver con Glitch Productions.");

// Introducción: la primera vez, Doll señala cada control y explica qué hace (los botones están en ruso
// y no todos entienden los símbolos; lo pidieron en el Discord el 01/12). Cada paso: qué partes de la
// ventana se iluminan y el texto. Los pasos cuyas partes no se ven (p. ej. el panel cerrado) se saltan.
// Android tiene los mismos pasos en Intro.kt, con «tocar» en vez de «clic».
const QList<PasoTexto> PASOS_INTRO = {
    {{}, QStringLiteral("Привет. Soy Doll.\n\nLos botones de este reproductor están en ruso, así que te los voy a "
                        "explicar una sola vez. Presta atención.")},
    {{QStringLiteral("abrir")},
     QStringLiteral("[+] ТРЕКИ = pistas.\n\nAquí abres canciones o una carpeta entera, o las agregas a la "
                    "lista. También puedes arrastrar archivos a la ventana.")},
    {{QStringLiteral("reproducir"), QStringLiteral("pausa"), QStringLiteral("stop")},
     QStringLiteral("▶ ИГРАТЬ = reproducir\n❚❚ ПАУЗА = pausa\n■ СТОП = detener "
                    "(vuelve al principio)\n\nLa barra espaciadora también pausa y sigue.")},
    {{QStringLiteral("anterior"), QStringLiteral("siguiente")},
     QStringLiteral("<< ПРЕД = canción anterior\n>> СЛЕД = canción siguiente\n\nCon Ctrl+← y Ctrl+→ también.")},
    {{QStringLiteral("barra")},
     QStringLiteral("Esta barra es el tiempo de la canción: haz clic o arrastra para ir a otra parte.\n\n"
                    "← y → adelantan o atrasan 5 segundos.")},
    {{QStringLiteral("lista"), QStringLiteral("aleatorio"), QStringLiteral("repetir")},
     QStringLiteral("≡ СПИСОК = muestra u oculta la biblioteca y la cola\n⤨ СЛУЧ = aleatorio\n"
                    "↻ = repetir: ВЫКЛ (no), ВСЕ (toda la lista) u ОДИН (una sola)")},
    {{QStringLiteral("volumen")}, QStringLiteral("◁)) es el volumen. También con ↑ y ↓.")},
    {{QStringLiteral("secciones"), QStringLiteral("biblioteca")},
     QStringLiteral("Aquí está tu música. A la izquierda eliges qué ver:\nТРЕКИ = canciones · "
                    "АЛЬБОМЫ = álbumes · АРТИСТЫ = artistas · ПАПКИ = carpetas\n\nПОИСК = buscar. "
                    "Doble clic reproduce; clic derecho, más opciones.")},
    {{QStringLiteral("cola")},
     QStringLiteral("ОЧЕРЕДЬ = la cola: lo que va a sonar. Arrastra para cambiar el orden y Supr quita.\n\n"
                    "Las líneas entre las partes se arrastran para cambiar su tamaño; me acuerdo de cómo las dejas.")},
    {{QStringLiteral("menu")},
     QStringLiteral("Si te olvidas de algo, esta introducción queda en ⋮, junto con los créditos.\n\n"
                    "Конец. Ahora sí: a escuchar música.")},
};

// ------------------------------------------------------------------------------ archivos

static const QStringList EXTENSIONES_AUDIO = {
    QStringLiteral("mp3"), QStringLiteral("wav"), QStringLiteral("flac"), QStringLiteral("ogg"),
    QStringLiteral("opus"), QStringLiteral("m4a"), QStringLiteral("aac"), QStringLiteral("wma"),
};

static bool esAudio(const QString &ruta)
{
    const qsizetype punto = ruta.lastIndexOf(QLatin1Char('.'));
    return punto >= 0 && EXTENSIONES_AUDIO.contains(ruta.mid(punto + 1).toLower());
}

// Todos los audios de adentro de la carpeta, con las subcarpetas, en orden natural (como os.walk)
static void recorrer(const QString &carpeta, QStringList &salida)
{
    QDir dir(carpeta);
    QStringList archivos = dir.entryList(QDir::Files | QDir::Hidden | QDir::System, QDir::NoSort);
    QStringList subcarpetas = dir.entryList(QDir::Dirs | QDir::NoDotAndDotDot | QDir::Hidden | QDir::System, QDir::NoSort);
    std::sort(archivos.begin(), archivos.end(), bib::menorNatural);
    std::sort(subcarpetas.begin(), subcarpetas.end(), bib::menorNatural);
    for (const QString &nombre : archivos)
        if (esAudio(nombre))
            salida.append(bib::limpia(carpeta + QLatin1Char('/') + nombre));
    for (const QString &sub : subcarpetas)
        recorrer(carpeta + QLatin1Char('/') + sub, salida);
}

// Archivos sueltos tal cual; de las carpetas, todos los audios de adentro (con subcarpetas)
QStringList expandirRutas(const QStringList &rutas)
{
    QStringList resultado;
    for (const QString &ruta : rutas) {
        const QFileInfo info(ruta);
        if (info.isDir())
            recorrer(bib::limpia(ruta), resultado);
        else if (info.isFile())
            resultado.append(bib::limpia(ruta));
    }
    return resultado;
}

QString formatoTiempo(qint64 ms)
{
    const qint64 segundos = qMax<qint64>(0, ms) / 1000;
    return QStringLiteral("%1:%2").arg(segundos / 60, 2, 10, QLatin1Char('0')).arg(segundos % 60, 2, 10, QLatin1Char('0'));
}

// ------------------------------------------------------------------------------ indexador

Indexador::Indexador(const QStringList &raices, const QString &archivoCache, QObject *padre)
    : QObject(padre), raices_(raices), archivoCache_(archivoCache)
{
}

Indexador::~Indexador()
{
    cancelar_ = true;
    if (hilo_) {
        hilo_->wait();
        delete hilo_;
    }
}

void Indexador::empezar()
{
    corriendo_ = true;
    hilo_ = QThread::create([this] { correr(); });
    hilo_->setObjectName(QStringLiteral("d011-biblioteca"));
    hilo_->start();
}

void Indexador::correr()
{
    auto cancelado = [this] { return cancelar_.load(); };
    const QStringList rutas = bib::buscarArchivos(raices_, cancelado, [this](int n) {
        emit avance(QStringLiteral("ИНДЕКСАЦИЯ: %1 archivos…").arg(n));
    });
    if (cancelar_) {
        corriendo_ = false;
        return;
    }
    const QJsonObject cache = bib::cargarCache(archivoCache_);
    QJsonObject nueva;
    const QList<Cancion> canciones = bib::indexar(rutas, cache, &nueva, cancelado, [this](int i, int n) {
        emit avance(QStringLiteral("ИНДЕКСАЦИЯ: etiquetas %1/%2…").arg(i).arg(n));
    });
    if (cancelar_) {
        corriendo_ = false;
        return;
    }
    bib::guardarCache(archivoCache_, nueva);
    corriendo_ = false;
    emit listo(canciones);
}

// ------------------------------------------------------------------------------ ventana

Ventana::Ventana()
{
    qRegisterMetaType<QList<Cancion>>();
    setWindowTitle(QStringLiteral("D011.EXE"));
    setMinimumWidth(540);
    setAcceptDrops(true);

    // Vigía: algunos archivos dañados quedan «sonando» en 0:00 sin que Qt avise ningún error
    vigia_.setInterval(1000);
    connect(&vigia_, &QTimer::timeout, this, &Ventana::vigilar);
    vigia_.start();

    audio_ = new QAudioOutput(this);
    player = new QMediaPlayer(this);
    player->setAudioOutput(audio_);
    connect(player, &QMediaPlayer::mediaStatusChanged, this, &Ventana::cambioEstadoMedia);
    connect(player, &QMediaPlayer::errorOccurred, this, &Ventana::errorReproduccion);
    connect(player, &QMediaPlayer::playbackStateChanged, this, &Ventana::cambioEstadoReproduccion);
    connect(player, &QMediaPlayer::positionChanged, this, &Ventana::cambioPosicion);
    connect(player, &QMediaPlayer::durationChanged, this, &Ventana::cambioDuracion);
    connect(player, &QMediaPlayer::metaDataChanged, this, &Ventana::cambioMetadatos);

    const QString rutaPortada = interfaz::buscarImagen(QStringLiteral("portada"));
    if (!rutaPortada.isEmpty())
        portadaDefecto_ = QPixmap(rutaPortada);
    const QString rutaFondo = interfaz::buscarImagen(QStringLiteral("fondo"));
    if (!rutaFondo.isEmpty())
        fondo_ = QPixmap(rutaFondo);
    QString rutaIcono = interfaz::buscarImagen(QStringLiteral("icono"));
    if (rutaIcono.isEmpty())
        rutaIcono = rutaPortada;
    if (!rutaIcono.isEmpty()) {
        const QIcon icono(rutaIcono);
        if (!icono.isNull())
            setWindowIcon(icono);
    }

    armarInterfaz();
    salidaBuffers_ = new QAudioBufferOutput(Visualizador::formato(), this);
    connect(salidaBuffers_, &QAudioBufferOutput::audioBufferReceived, visualizador, &Visualizador::recibir);
    player->setAudioBufferOutput(salidaBuffers_);
    armarAtajos();
    cargarAjustes();
    ponerPortada({});
    actualizarVisor();
}

Ventana::~Ventana()
{
    soltarTeclasGlobales();
}

// ------------------------------------------------------------------------------ interfaz

void Ventana::armarInterfaz()
{
    ui = interfaz::llenar(this, QStringLiteral("ventana.ui"));
    auto boton = [this](const QString &nombre, auto accion) {
        auto *b = interfaz::hijo<QPushButton>(ui, nombre);
        connect(b, &QPushButton::clicked, this, accion);
        return b;
    };

    botonMenu_ = boton(QStringLiteral("menuGeneral"), [this] { menuGeneral(); });
    pantalla = interfaz::hijo<QLabel>(ui, QStringLiteral("pantalla"));
    visualizador = interfaz::hijo<Visualizador>(ui, QStringLiteral("visualizador"));
    portada = interfaz::hijo<QLabel>(ui, QStringLiteral("portada"));
    tamPortada_ = qMax(16, portada->minimumWidth() - 2);   // sin el borde

    barra = interfaz::hijo<BarraTiempo>(ui, QStringLiteral("barraTiempo"));
    connect(barra, &QSlider::sliderReleased, this, [this] { player->setPosition(barra->value()); });
    connect(barra, &QSlider::sliderMoved, this, [this] { actualizarVisor(); });

    botonAnterior_ = boton(QStringLiteral("botonAnterior"), [this] { anterior(); });
    botonReproducir_ = boton(QStringLiteral("botonReproducir"), [this] { reproducir(); });
    botonPausa_ = boton(QStringLiteral("botonPausa"), [this] { pausar(); });
    botonStop_ = boton(QStringLiteral("botonStop"), [this] { detener(); });
    botonSiguiente_ = boton(QStringLiteral("botonSiguiente"), [this] { siguiente(); });
    botonAbrir = boton(QStringLiteral("botonAbrir"), [this] { menuAbrir(); });

    botonLista_ = boton(QStringLiteral("botonLista"), [this](bool marcado) { mostrarLista(marcado); });
    botonAleatorio_ = boton(QStringLiteral("botonAleatorio"), [this] { cambiarAleatorio(); });
    botonRepetir = boton(QStringLiteral("botonRepetir"), [this] { cambiarRepetir(); });
    etiquetaVolumen_ = interfaz::hijo<QLabel>(ui, QStringLiteral("etiquetaVolumen"));
    volumen = interfaz::hijo<QSlider>(ui, QStringLiteral("volumen"));
    valorVolumen_ = interfaz::hijo<QLabel>(ui, QStringLiteral("valorVolumen"));
    connect(volumen, &QSlider::valueChanged, this, &Ventana::cambiarVolumen);
    // El volumen va en la salida de audio, no en la canción: vale desde el principio y se mantiene al cambiar de tema
    cambiarVolumen(volumen->value());
    mostrarModos();

    // Como Elisa: el reproductor arriba y, abajo, tres paneles (secciones | biblioteca | cola); entre las
    // partes hay divisores que se arrastran, y sus tamaños se guardan al cerrar
    divisorPrincipal = interfaz::hijo<QSplitter>(ui, QStringLiteral("divisorPrincipal"));
    divisorPrincipal->setStretchFactor(0, 0);   // al agrandar la ventana crecen los paneles
    divisorPrincipal->setStretchFactor(1, 1);
    panelSecciones_ = interfaz::hijo(ui, QStringLiteral("panelSecciones"));
    panelBiblioteca_ = interfaz::hijo(ui, QStringLiteral("panelBiblioteca"));
    panelCola_ = interfaz::hijo(ui, QStringLiteral("panelCola"));
    resumenCola = interfaz::hijo<QLabel>(ui, QStringLiteral("resumenCola"));
    boton(QStringLiteral("botonMenuCola"), [this] { menuCola(); });

    panelLista = interfaz::hijo<QListWidget>(ui, QStringLiteral("lista"));
    connect(panelLista, &QWidget::customContextMenuRequested, this, &Ventana::menuLista);
    connect(panelLista, &QListWidget::itemDoubleClicked, this,
            [this](QListWidgetItem *item) { tocarFila(panelLista->row(item)); });
    connect(panelLista->model(), &QAbstractItemModel::rowsMoved, this,
            [this] { QTimer::singleShot(0, this, &Ventana::listaReordenada); });
    armarBiblioteca();
    panel->hide();
}

void Ventana::armarAtajos()
{
    const QList<QPair<QString, std::function<void()>>> atajos = {
        {QStringLiteral("Space"), [this] { alternar(); }},
        {QStringLiteral("Left"), [this] { saltar(-SALTO_MS); }},
        {QStringLiteral("Right"), [this] { saltar(SALTO_MS); }},
        {QStringLiteral("Ctrl+Left"), [this] { anterior(false); }},
        {QStringLiteral("Ctrl+Right"), [this] { siguiente(false); }},
        {QStringLiteral("Up"), [this] { volumen->setValue(volumen->value() + 5); }},
        {QStringLiteral("Down"), [this] { volumen->setValue(volumen->value() - 5); }},
        {QStringLiteral("L"), [this] { botonLista_->click(); }},
        {QStringLiteral("S"), [this] { botonAleatorio_->click(); }},
        {QStringLiteral("R"), [this] { botonRepetir->click(); }},
        {QStringLiteral("Ctrl+O"), [this] { abrir(true, false); }},
        {QStringLiteral("Del"), [this] { quitarElegidos(); }},
        {QStringLiteral("Ctrl+F"), [this] { irAlBuscador(); }},
        {QStringLiteral("Esc"), [this] { escape(); }},
    };
    for (const auto &[teclas, accion] : atajos)
        new QShortcut(QKeySequence(teclas), this, accion);
    // Teclas multimedia con la ventana adelante (en Windows además se registran globales)
    const QList<QPair<int, std::function<void()>>> multimedia = {
        {Qt::Key_MediaTogglePlayPause, [this] { alternar(); }},
        {Qt::Key_MediaPlay, [this] { alternar(); }},
        {Qt::Key_MediaPause, [this] { pausar(false); }},
        {Qt::Key_MediaNext, [this] { siguiente(false); }},
        {Qt::Key_MediaPrevious, [this] { anterior(false); }},
        {Qt::Key_MediaStop, [this] { detener(false); }},
    };
    for (const auto &[tecla, accion] : multimedia)
        new QShortcut(QKeySequence(tecla), this, accion);
}

void Ventana::resizeEvent(QResizeEvent *evento)
{
    QWidget::resizeEvent(evento);
    actualizarVisor();   // recalcula el recorte del nombre
}

void Ventana::ponerPortada(const QByteArray &datos)
{
    QPixmap imagen;
    if (!datos.isEmpty())
        imagen.loadFromData(datos);
    if (imagen.isNull())
        imagen = portadaDefecto_;
    if (imagen.isNull())
        portada->setText(QStringLiteral("NO\nSIGNAL"));
    else
        portada->setPixmap(imagen.scaled(tamPortada_, tamPortada_, Qt::KeepAspectRatio, Qt::SmoothTransformation));
}

void Ventana::mostrarModos()
{
    botonAleatorio_->setChecked(aleatorio);
    const QString texto = repetir == QLatin1String("todo")  ? QStringLiteral("↻ ВСЕ")
                          : repetir == QLatin1String("uno") ? QStringLiteral("↻ ОДИН")
                                                            : QStringLiteral("↻ ВЫКЛ");
    botonRepetir->setText(texto);
    botonRepetir->setStyleSheet(repetir != QLatin1String("no")
                                    ? QStringLiteral("background: #3a0010; color: #ffffff; border-color: %1;").arg(colores::ROJO)
                                    : QString());
}

QString Ventana::textoTema(const QString &ruta) const
{
    auto [titulo, artista] = titulos.value(ruta);
    if (titulo.isEmpty() && artista.isEmpty()) {   // si está en la biblioteca, ya se leyeron sus etiquetas
        const auto it = porRuta.constFind(bib::norm(ruta));
        if (it != porRuta.constEnd()) {
            titulo = it->titulo;
            artista = it->artista;
        }
    }
    if (!titulo.isEmpty() && !artista.isEmpty())
        return artista + QStringLiteral(" — ") + titulo;
    return !titulo.isEmpty() ? titulo : bib::nombreDe(ruta);
}

void Ventana::actualizarVisor()
{
    QString texto;
    QString color;
    if (player->source().isEmpty()) {
        texto = QStringLiteral("[!] ОЧЕРЕДЬ ПУСТА.\n[!] НЕТ ТРЕКОВ В ПАМЯТИ...\n[!] ОЖИДАНИЕ АУДИОФАЙЛА...");
        color = QStringLiteral("#666666");
    } else {
        const QFontMetrics metricas(pantalla->font());
        const int ancho = qMax(60, pantalla->width() - 24);
        auto recortar = [&](const QString &linea) { return metricas.elidedText(linea, Qt::ElideRight, ancho); };
        const QString ruta = player->source().toLocalFile();
        const auto [titulo, artista] = titulos.value(ruta);
        QString estado, ultima;
        if (!ultimoError.isEmpty()) {
            estado = QStringLiteral("ОШИБКА");
            color = colores::ROJO;
            ultima = recortar(QStringLiteral("ERR: ") + ultimoError);
        } else {
            switch (player->playbackState()) {
            case QMediaPlayer::PlayingState:
                estado = QStringLiteral("ИГРАЕТ");
                color = QStringLiteral("#ff3333");
                break;
            case QMediaPlayer::PausedState:
                estado = QStringLiteral("ПРИОСТАНОВЛЕНО");
                color = QStringLiteral("#ffaa00");
                break;
            default:
                estado = QStringLiteral("РЕЖИМ ОЖИДАНИЯ");
                color = QStringLiteral("#888888");
            }
            ultima = QStringLiteral("SOLVER: ACTIVE_NODE_OK");
        }
        QString extras;
        if (lista.size() > 1)
            extras += QStringLiteral("  %1/%2").arg(indice + 1).arg(lista.size());
        if (aleatorio)
            extras += QStringLiteral("  ⤨");
        if (repetir != QLatin1String("no"))
            extras += QStringLiteral("  ↻") + (repetir == QLatin1String("uno") ? QStringLiteral("1") : QString());
        const qint64 posicion = barra->isSliderDown() ? barra->value() : player->position();
        const QString tiempo = formatoTiempo(posicion) + QStringLiteral(" / ") + formatoTiempo(player->duration());
        texto = QStringList{
            recortar(QStringLiteral("ТРЕК: ") + (titulo.isEmpty() ? bib::nombreDe(ruta) : titulo)),
            recortar(QStringLiteral("ИСП.: ") + (artista.isEmpty() ? QStringLiteral("—") : artista)),
            QStringLiteral("Статус: [%1]%2").arg(estado, extras),
            QStringLiteral("ВРЕМЯ: [ %1 ]").arg(tiempo),
            ultima,
        }.join(QLatin1Char('\n'));
    }
    pantalla->setText(texto);
    if (color != colorPantalla_) {   // no re-aplicar el estilo en cada tic
        colorPantalla_ = color;
        pantalla->setStyleSheet(QStringLiteral("color: %1;").arg(color));
    }
}

// ------------------------------------------------------------------------------ la lista

bool Ventana::listaAbierta() const
{
    // isHidden y no isVisible: antes de mostrar la ventana, isVisible da false igual
    return !panel->isHidden();
}

void Ventana::mostrarLista(bool visible, bool ajustarTamano)
{
    if (visible == listaAbierta()) {
        botonLista_->setChecked(visible);
        return;
    }
    botonLista_->setChecked(visible);
    const bool ajustar = ajustarTamano && !(isMaximized() || isFullScreen());
    int alto = height();
    if (!visible && ajustar) {
        // Para volver igual: el alto de la ventana y dónde estaba el divisor de arriba
        antesDeOcultar_ = qMakePair(height(), divisorPrincipal->saveState());
        alto = height() - (panel->height() + divisorPrincipal->handleWidth());
    }
    panel->setVisible(visible);
    // El panel está dentro del divisor, dentro del widget del .ui: que el tamaño mínimo de la ventana se
    // recalcule ya (si no, al ocultarlo sigue contando y la ventana no se achica)
    QApplication::sendPostedEvents(nullptr, QEvent::LayoutRequest);
    if (ui->layout())
        ui->layout()->activate();
    if (layout())
        layout()->activate();
    if (ajustar) {
        if (visible) {
            if (antesDeOcultar_) {
                resize(width(), antesDeOcultar_->first);
                divisorPrincipal->restoreState(antesDeOcultar_->second);
            } else {
                resize(width(), height() + 320);
            }
        } else {
            resize(width(), alto);
        }
        entrarEnPantalla();
    }
    if (visible) {
        refrescarLista();
        refrescarBiblioteca();
    }
}

// Si al crecer la ventana se sale por abajo, la sube; si ni así entra, la achica
void Ventana::entrarEnPantalla()
{
    if (!screen() || !isVisible())
        return;
    const QRect pantallaDisponible = screen()->availableGeometry();
    QRect marco = frameGeometry();
    const int sobra = marco.height() - pantallaDisponible.height();
    if (sobra > 0) {
        resize(width(), qMax(minimumSizeHint().height(), height() - sobra));
        marco = frameGeometry();
    }
    if (marco.bottom() > pantallaDisponible.bottom())
        move(x(), qMax(pantallaDisponible.top(), y() - (marco.bottom() - pantallaDisponible.bottom())));
}

void Ventana::refrescarLista()
{
    if (!listaAbierta())
        return;
    panelLista->clear();
    for (const QString &ruta : std::as_const(lista)) {
        auto *item = new QListWidgetItem(textoTema(ruta));
        item->setData(ROL_RUTA, ruta);
        item->setToolTip(QDir::toNativeSeparators(ruta));
        panelLista->addItem(item);
    }
    marcarActual();
    resumirCola();
}

void Ventana::marcarActual()
{
    for (int fila = 0; fila < panelLista->count(); ++fila) {
        QListWidgetItem *item = panelLista->item(fila);
        const bool actual = fila == indice && !lista.isEmpty();
        item->setData(ROL_ACTUAL, actual);
        item->setText((actual ? QStringLiteral("▶ ") : QStringLiteral("   ")) + textoTema(item->data(ROL_RUTA).toString()));
        QFont fuente = item->font();
        fuente.setBold(actual);
        item->setFont(fuente);
        item->setForeground(QColor(actual ? colores::ROJO : colores::TEXTO));
    }
    if (indice >= 0 && indice < panelLista->count())
        panelLista->scrollToItem(panelLista->item(indice));
}

// Después de arrastrar temas dentro de la lista
void Ventana::listaReordenada()
{
    QStringList rutas;
    int nuevo = indice;
    for (int fila = 0; fila < panelLista->count(); ++fila) {
        QListWidgetItem *item = panelLista->item(fila);
        rutas.append(item->data(ROL_RUTA).toString());
        if (item->data(ROL_ACTUAL).toBool())
            nuevo = fila;
    }
    if (rutas == lista && nuevo == indice)
        return;
    lista = rutas;
    indice = nuevo;
    rehacerOrden();
    marcarActual();
    actualizarVisor();
}

void Ventana::menuLista(const QPoint &punto)
{
    QListWidgetItem *item = panelLista->itemAt(punto);
    QMenu menu(this);
    if (item) {
        menu.addAction(QStringLiteral("Reproducir"), this, [this, item] { tocarFila(panelLista->row(item)); });
        menu.addAction(QStringLiteral("Quitar de la lista (Supr)"), this, [this] { quitarElegidos(); });
        menu.addAction(QStringLiteral("Borrar del disco…"), this, [this] { borrarElegidasCola(); });
        menu.addSeparator();
    }
    accionesCola(&menu);
    menu.exec(panelLista->viewport()->mapToGlobal(punto));
}

// El ⋮ de la cabecera de la cola (como los botones de la lista de Elisa)
void Ventana::menuCola()
{
    QMenu menu(this);
    if (!lista.isEmpty()) {
        menu.addAction(QStringLiteral("Ir a la que suena"), this, [this] { irALaActual(); });
        menu.addSeparator();
    }
    accionesCola(&menu);
    auto *boton = qobject_cast<QPushButton *>(sender());
    QWidget *ancla = boton ? static_cast<QWidget *>(boton) : panelLista;
    menu.exec(ancla->mapToGlobal(ancla->rect().bottomLeft()));
}

void Ventana::accionesCola(QMenu *menu)
{
    if (!lista.isEmpty())
        menu->addAction(QStringLiteral("Vaciar la lista"), this, [this] { vaciarLista(); });
    menu->addAction(QStringLiteral("Agregar archivos…"), this, [this] { abrir(true, true); });
    menu->addAction(QStringLiteral("Agregar carpeta…"), this, [this] { abrir(false, true); });
}

void Ventana::irALaActual()
{
    if (QListWidgetItem *item = panelLista->item(indice))
        panelLista->scrollToItem(item, QAbstractItemView::PositionAtCenter);
}

// El pie de la cola: cuántas canciones y cuánto duran (las que se sabe por la biblioteca)
void Ventana::resumirCola()
{
    qint64 total = 0;
    int sabidas = 0;
    for (const QString &ruta : std::as_const(lista)) {
        const auto it = porRuta.constFind(bib::norm(ruta));
        if (it != porRuta.constEnd() && it->duracion > 0) {
            total += it->duracion;
            ++sabidas;
        }
    }
    if (lista.isEmpty()) {
        resumenCola->setText(QStringLiteral("Vacía. [+] ТРЕКИ para abrir canciones o una carpeta."));
        return;
    }
    const qint64 segundos = total / 1000;
    const qint64 horas = segundos / 3600;
    const qint64 resto = segundos % 3600;
    const QString duracion = horas ? QStringLiteral("%1:%2:%3")
                                         .arg(horas)
                                         .arg(resto / 60, 2, 10, QLatin1Char('0'))
                                         .arg(resto % 60, 2, 10, QLatin1Char('0'))
                                   : formatoTiempo(total);
    const QString aprox = sabidas == lista.size() ? QString() : QStringLiteral("≥ ");
    const QString cancionesTexto = lista.size() == 1 ? QStringLiteral("canción") : QStringLiteral("canciones");
    resumenCola->setText(total ? QStringLiteral("%1 %2 · %3%4").arg(lista.size()).arg(cancionesTexto, aprox, duracion)
                               : QStringLiteral("%1 %2").arg(lista.size()).arg(cancionesTexto));
}

void Ventana::tocarFila(int fila)
{
    if (fila >= 0 && fila < lista.size()) {
        indice = fila;
        erroresSeguidos_ = 0;
        rehacerOrden();
        tocarActual();
    }
}

// Saca esas filas de la cola; si una era la que sonaba, pasa a la siguiente (y la suelta)
static void quitarFilas(Ventana *v, QList<int> filas, const std::function<void(bool)> &tocarActual)
{
    std::sort(filas.begin(), filas.end(), std::greater<int>());
    filas.erase(std::unique(filas.begin(), filas.end()), filas.end());
    if (filas.isEmpty())
        return;
    const bool quitandoActual = filas.contains(v->indice);
    const bool sonando = v->player->playbackState() == QMediaPlayer::PlayingState;
    for (int fila : std::as_const(filas)) {
        v->lista.removeAt(fila);
        if (fila < v->indice)
            --v->indice;
    }
    if (v->lista.isEmpty()) {
        v->vaciarLista();
        return;
    }
    v->indice = qMin(v->indice, int(v->lista.size()) - 1);
    v->rehacerOrden();
    if (quitandoActual)
        tocarActual(sonando);
}

void Ventana::quitarElegidos()
{
    if (!listaAbierta())
        return;
    QList<int> filas;
    for (QListWidgetItem *item : panelLista->selectedItems())
        filas.append(panelLista->row(item));
    if (filas.isEmpty())
        return;
    quitarFilas(this, filas, [this](bool sonando) { tocarActual(sonando); });
    refrescarLista();
    actualizarVisor();
}

void Ventana::vaciarLista()
{
    lista.clear();
    indice = 0;
    orden.clear();
    posOrden = 0;
    ultimoError.clear();
    player->stop();
    player->setSource(QUrl());
    ponerPortada({});
    refrescarLista();
    actualizarVisor();
}

// ------------------------------------------------------------------------------ borrar del disco

void Ventana::borrarElegidasCola()
{
    QStringList rutas;
    for (QListWidgetItem *item : panelLista->selectedItems())
        rutas.append(item->data(ROL_RUTA).toString());
    borrarDelDisco(rutas);
}

void Ventana::borrarDelDisco(const QStringList &entrada)
{
    QStringList rutas;
    for (const QString &r : entrada)
        if (!r.isEmpty() && !rutas.contains(bib::limpia(r)))
            rutas.append(bib::limpia(r));
    if (rutas.isEmpty())
        return;
    bool si;
    if (confirmarBorrado) {
        si = confirmarBorrado(rutas);
    } else {
        QStringList nombres;
        for (const QString &r : rutas.mid(0, 10))
            nombres.append(bib::nombreDe(r));
        if (rutas.size() > 10)
            nombres.append(QStringLiteral("… y %1 más").arg(rutas.size() - 10));
        const QString pregunta = rutas.size() == 1 ? QStringLiteral("¿Mandar esta canción a la papelera?")
                                                   : QStringLiteral("¿Mandar estas %1 canciones a la papelera?").arg(rutas.size());
        si = QMessageBox::question(this, QStringLiteral("Borrar del disco"),
                                   pregunta + QStringLiteral("\n\n") + nombres.join(QLatin1Char('\n'))) == QMessageBox::Yes;
    }
    if (!si)
        return;

    // 1) Primero se sacan de la cola: si una sonaba, el reproductor la suelta (Windows no deja borrar
    //    un archivo abierto)
    QSet<QString> claves;
    for (const QString &r : std::as_const(rutas))
        claves.insert(bib::norm(r));
    QList<int> filas;
    for (int i = 0; i < lista.size(); ++i)
        if (claves.contains(bib::norm(lista[i])))
            filas.append(i);
    quitarFilas(this, filas, [this](bool sonando) { tocarActual(sonando); });

    // 2) A la papelera (se pueden recuperar). Si el reproductor todavía no soltó el archivo, se reintenta.
    QStringList fallaron;
    for (const QString &r : std::as_const(rutas)) {
        bool listo = QFile::moveToTrash(r);
        for (int intento = 0; !listo && intento < 5 && QFileInfo::exists(r); ++intento) {
            QThread::msleep(150);
            QCoreApplication::processEvents();
            listo = QFile::moveToTrash(r);
        }
        if (!listo)
            fallaron.append(r);
    }

    // 3) Las que se borraron salen también de la biblioteca
    QSet<QString> borradas = claves;
    for (const QString &r : std::as_const(fallaron))
        borradas.remove(bib::norm(r));
    canciones.removeIf([&](const Cancion &c) { return borradas.contains(bib::norm(c.ruta)); });
    for (const QString &clave : std::as_const(borradas))
        porRuta.remove(clave);
    refrescarLista();
    refrescarBiblioteca();
    actualizarVisor();

    if (!fallaron.isEmpty()) {
        if (avisarFallasBorrado) {
            avisarFallasBorrado(fallaron);
        } else {
            QStringList nativas;
            for (const QString &r : std::as_const(fallaron))
                nativas.append(QDir::toNativeSeparators(r));
            QMessageBox::warning(this, QStringLiteral("Borrar del disco"),
                                 QStringLiteral("No se pudieron borrar:\n") + nativas.join(QLatin1Char('\n')));
        }
    }
}

// ------------------------------------------------------------------------------ abrir y soltar

void Ventana::menuAbrir()
{
    QMenu menu(this);
    menu.addAction(QStringLiteral("Abrir archivos…  (Ctrl+O)"), this, [this] { abrir(true, false); });
    menu.addAction(QStringLiteral("Abrir carpeta…"), this, [this] { abrir(false, false); });
    menu.addSeparator();
    menu.addAction(QStringLiteral("Agregar archivos a la lista…"), this, [this] { abrir(true, true); });
    menu.addAction(QStringLiteral("Agregar carpeta a la lista…"), this, [this] { abrir(false, true); });
    menu.exec(botonAbrir->mapToGlobal(botonAbrir->rect().bottomLeft()));
}

void Ventana::abrir(bool archivos, bool agregar)
{
    QStringList rutas;
    if (archivos) {
        QStringList patrones;
        for (const QString &e : EXTENSIONES_AUDIO)
            patrones << QStringLiteral("*.") + e << QStringLiteral("*.") + e.toUpper();
        rutas = QFileDialog::getOpenFileNames(this, QStringLiteral("Seleccionar archivos de audio"), QString(),
                                              QStringLiteral("Archivos de audio (%1)").arg(patrones.join(QLatin1Char(' '))));
    } else {
        const QString carpeta = QFileDialog::getExistingDirectory(this, QStringLiteral("Seleccionar una carpeta con música"));
        if (!carpeta.isEmpty())
            rutas.append(carpeta);
    }
    rutas = expandirRutas(rutas);
    if (rutas.isEmpty())
        return;
    if (agregar)
        agregarRutas(rutas);
    else
        cargarRutas(rutas);
}

// Reemplaza la lista. `rutas` pueden ser archivos o carpetas.
void Ventana::cargarRutas(const QStringList &entrada, bool reproducirYa, int indiceInicial, qint64 posicion)
{
    const QStringList rutas = expandirRutas(entrada);
    if (rutas.isEmpty())
        return;
    lista = rutas;
    indice = qBound(0, indiceInicial, int(rutas.size()) - 1);
    erroresSeguidos_ = 0;
    rehacerOrden();
    posicionPendiente_ = posicion;
    tocarActual(reproducirYa);
    refrescarLista();
}

// Agrega al final; si no había nada, carga y reproduce
void Ventana::agregarRutas(const QStringList &entrada)
{
    const QStringList rutas = expandirRutas(entrada);
    if (rutas.isEmpty())
        return;
    if (lista.isEmpty()) {
        cargarRutas(rutas);
        return;
    }
    lista.append(rutas);
    rehacerOrden();
    refrescarLista();
    actualizarVisor();
}

void Ventana::dragEnterEvent(QDragEnterEvent *evento)
{
    // Con la introducción abierta no se sueltan archivos (sonarían por debajo del velo)
    if (evento->mimeData()->hasUrls() && !intro)
        evento->acceptProposedAction();
}

void Ventana::dragMoveEvent(QDragMoveEvent *evento)
{
    if (evento->mimeData()->hasUrls() && !intro)
        evento->acceptProposedAction();
}

void Ventana::dropEvent(QDropEvent *evento)
{
    soltar(evento->mimeData()->urls(), evento->position().toPoint(), evento->modifiers());
    evento->acceptProposedAction();
}

void Ventana::soltar(const QList<QUrl> &urls, const QPoint &punto, Qt::KeyboardModifiers modificadores)
{
    QStringList rutas;
    for (const QUrl &url : urls)
        if (url.isLocalFile())
            rutas.append(url.toLocalFile());
    if (rutas.isEmpty())
        return;
    const QPoint enCola = panelCola_->mapFrom(this, punto);
    const bool sobreLista = listaAbierta() && panelCola_->rect().contains(enCola);
    const bool conCtrl = modificadores & Qt::ControlModifier;
    if (sobreLista || conCtrl)
        agregarRutas(rutas);
    else
        cargarRutas(rutas);
}

// ------------------------------------------------------------------------------ reproducción

// Orden de reproducción: el de la lista, o mezclado empezando por el tema actual
void Ventana::rehacerOrden()
{
    const int n = int(lista.size());
    orden.clear();
    for (int i = 0; i < n; ++i)
        orden.append(i);
    if (aleatorio && n > 1) {
        QList<int> resto;
        for (int i : std::as_const(orden))
            if (i != indice)
                resto.append(i);
        std::shuffle(resto.begin(), resto.end(), *QRandomGenerator::global());
        orden = QList<int>{indice} + resto;
    }
    posOrden = n ? int(orden.indexOf(indice)) : 0;
}

// Mueve indice según el orden. false si se terminó la lista (y no hay que repetir).
bool Ventana::avanzar(int paso, bool automatico)
{
    const int n = int(lista.size());
    if (!n)
        return false;
    const int posicion = posOrden + paso;
    if (posicion >= 0 && posicion < n) {
        posOrden = posicion;
    } else if (automatico && repetir == QLatin1String("no")) {
        return false;
    } else if (posicion >= n && aleatorio && n > 1) {
        // Vuelta nueva, mezclada otra vez, sin repetir el último tema al empezar
        QList<int> nuevo;
        for (int i = 0; i < n; ++i)
            nuevo.append(i);
        std::shuffle(nuevo.begin(), nuevo.end(), *QRandomGenerator::global());
        if (nuevo.first() == indice)
            nuevo.append(nuevo.takeFirst());
        orden = nuevo;
        posOrden = 0;
    } else {
        posOrden = ((posicion % n) + n) % n;
    }
    indice = orden[posOrden];
    return true;
}

void Ventana::tocarActual(bool reproducirYa)
{
    if (lista.isEmpty())
        return;
    const QString ruta = lista[indice];
    ultimoError.clear();
    ultimaPosicion_ = -1;
    segundosQuieto_ = 0;
    if (!titulos.contains(ruta)) {
        QString titulo, artista;
        const auto it = porRuta.constFind(bib::norm(ruta));
        if (it != porRuta.constEnd() && (!it->titulo.isEmpty() || !it->artista.isEmpty())) {
            titulo = it->titulo;
            artista = it->artista;
        } else {
            const Etiquetas e = leerEtiquetas(ruta);
            titulo = e.titulo;
            artista = e.artista;
        }
        if (!titulo.isEmpty() || !artista.isEmpty())
            titulos.insert(ruta, {titulo, artista});
    }
    ponerPortada(leerPortada(ruta));
    player->setSource(QUrl::fromLocalFile(ruta));
    if (reproducirYa)
        player->play();
    marcarActual();
    marcarActualBiblioteca();
    actualizarVisor();
}

// Reproducir o pausar (Espacio y la tecla ▶︎⏸)
void Ventana::alternar()
{
    if (player->playbackState() == QMediaPlayer::PlayingState)
        player->pause();
    else
        reproducir(false);
}

void Ventana::reproducir(bool aviso)
{
    if (!player->source().isEmpty())
        player->play();
    else if (!lista.isEmpty())
        tocarActual();
    else if (aviso)
        QMessageBox::warning(this, QStringLiteral("Предупреждение!"), QStringLiteral("Сначала загрузите трек."));
}

void Ventana::pausar(bool aviso)
{
    if (player->source().isEmpty()) {
        if (aviso)
            QMessageBox::warning(this, QStringLiteral("внимание"), QStringLiteral("Очередь пуста."));
    } else if (player->playbackState() == QMediaPlayer::PlayingState) {
        player->pause();
    } else if (player->playbackState() == QMediaPlayer::PausedState) {
        player->play();
    }
}

void Ventana::detener(bool aviso)
{
    if (player->source().isEmpty()) {
        if (aviso)
            QMessageBox::warning(this, QStringLiteral("Ошибка [!]"), QStringLiteral("Нечего останавливать."));
    } else {
        player->stop();
    }
}

void Ventana::siguiente(bool aviso)
{
    if (lista.isEmpty()) {
        if (aviso)
            QMessageBox::warning(this, QStringLiteral("внимание!"), QStringLiteral("Репертуар пуст. Загрузите треки."));
        return;
    }
    avanzar(1);
    erroresSeguidos_ = 0;
    tocarActual();
}

void Ventana::anterior(bool aviso)
{
    if (lista.isEmpty()) {
        if (aviso)
            QMessageBox::warning(this, QStringLiteral("Предупреждение!"), QStringLiteral("[!] ПЛЕЙЛИСТ ПУСТ."));
        return;
    }
    // Como en casi todos los reproductores: si ya avanzó un poco, vuelve al principio del tema
    if (player->position() > 3000 && ultimoError.isEmpty()) {
        player->setPosition(0);
        return;
    }
    avanzar(-1);
    erroresSeguidos_ = 0;
    tocarActual();
}

void Ventana::saltar(qint64 ms)
{
    if (player->isSeekable() && player->duration() > 0)
        player->setPosition(qBound<qint64>(0, player->position() + ms, player->duration() - 500));
}

void Ventana::cambiarAleatorio()
{
    aleatorio = !aleatorio;
    rehacerOrden();
    mostrarModos();
    actualizarVisor();
}

void Ventana::cambiarRepetir()
{
    repetir = REPETIR[(REPETIR.indexOf(repetir) + 1) % REPETIR.size()];
    mostrarModos();
    actualizarVisor();
}

void Ventana::cambiarVolumen(int valor)
{
    // La barra va en escala «de oído» (logarítmica); Qt quiere lineal
    const float lineal = QtAudio::convertVolume(valor / 100.0f, QtAudio::LogarithmicVolumeScale, QtAudio::LinearVolumeScale);
    audio_->setVolume(lineal);
    valorVolumen_->setText(QString::number(valor));
}

void Ventana::cambioPosicion(qint64 posicion)
{
    if (posicion > 0)
        erroresSeguidos_ = 0;   // este tema sí suena
    if (!barra->isSliderDown()) {
        const QSignalBlocker bloqueo(barra);
        barra->setValue(int(posicion));
    }
    actualizarVisor();
}

void Ventana::cambioDuracion(qint64 duracion)
{
    barra->setRange(0, int(qMax<qint64>(0, duracion)));
    actualizarVisor();
}

void Ventana::cambioEstadoReproduccion(QMediaPlayer::PlaybackState estado)
{
    visualizador->ponerActivo(estado == QMediaPlayer::PlayingState);
    actualizarVisor();
}

// Si TagLib no dio título o artista, usa los que lee Qt
void Ventana::cambioMetadatos()
{
    const QString ruta = player->source().toLocalFile();
    if (ruta.isEmpty() || titulos.contains(ruta))
        return;
    const QMediaMetaData datos = player->metaData();
    const QString titulo = datos.stringValue(QMediaMetaData::Title).trimmed();
    QString artista = datos.stringValue(QMediaMetaData::ContributingArtist).trimmed();
    if (artista.isEmpty())
        artista = datos.stringValue(QMediaMetaData::AlbumArtist).trimmed();
    if (!titulo.isEmpty() || !artista.isEmpty()) {
        titulos.insert(ruta, {titulo, artista});
        marcarActual();
        actualizarVisor();
    }
}

void Ventana::cambioEstadoMedia(QMediaPlayer::MediaStatus estado)
{
    if ((estado == QMediaPlayer::LoadedMedia || estado == QMediaPlayer::BufferedMedia) && posicionPendiente_ > 0) {
        player->setPosition(posicionPendiente_);   // donde había quedado al cerrar
        posicionPendiente_ = 0;
    }
    if (estado == QMediaPlayer::EndOfMedia) {
        if (repetir == QLatin1String("uno")) {
            player->setPosition(0);
            player->play();
        } else if (avanzar(1, true)) {
            tocarActual();
        } else if (!lista.isEmpty()) {
            // Terminó la lista: queda cargado el primer tema, en pausa
            posOrden = 0;
            indice = orden.value(0);
            tocarActual(false);
        }
        return;
    }
    actualizarVisor();
}

void Ventana::errorReproduccion(QMediaPlayer::Error error, const QString &mensaje)
{
    if (error == QMediaPlayer::NoError)
        return;
    ultimoError = mensaje.isEmpty() ? QStringLiteral("no se pudo reproducir") : mensaje;
    ++erroresSeguidos_;
    actualizarVisor();
    // Pasa solo al siguiente, salvo que ya hayan fallado todos seguidos
    if (lista.size() > 1 && erroresSeguidos_ < lista.size()) {
        const int indiceAntes = indice;
        QTimer::singleShot(1500, this, [this, indiceAntes] { saltarPorError(indiceAntes); });
    }
}

void Ventana::vigilar()
{
    if (player->playbackState() != QMediaPlayer::PlayingState || !ultimoError.isEmpty()) {
        segundosQuieto_ = 0;
        return;
    }
    const qint64 posicion = player->position();
    if (posicion == ultimaPosicion_) {
        ++segundosQuieto_;
    } else {
        ultimaPosicion_ = posicion;
        segundosQuieto_ = 0;
    }
    if (segundosQuieto_ >= 3) {
        segundosQuieto_ = 0;
        errorReproduccion(QMediaPlayer::FormatError, QStringLiteral("el archivo no suena (¿dañado?)"));
    }
}

void Ventana::saltarPorError(int indiceAntes)
{
    if (indiceAntes != indice || ultimoError.isEmpty())
        return;   // mientras tanto se eligió otro tema
    avanzar(1);
    tocarActual();
}

// ------------------------------------------------------------------------------ biblioteca

void Ventana::armarBiblioteca()
{
    QSettings a = ajustes();
    for (const QString &r : a.value(QStringLiteral("lista_negra")).toStringList())
        negra.insert(bib::limpia(r));
    raices = raicesActuales();

    panel = interfaz::hijo<QSplitter>(ui, QStringLiteral("panel"));
    panel->setStretchFactor(0, 0);
    panel->setStretchFactor(1, 1);   // la biblioteca es la que crece
    panel->setStretchFactor(2, 0);
    buscador = interfaz::hijo<QLineEdit>(ui, QStringLiteral("buscador"));
    // Solo con clic o Ctrl+F (focusPolicy del .ui): si no, al abrir se quedaría con el foco y Espacio,
    // S, R… se escribirían ahí
    setFocusPolicy(Qt::ClickFocus);
    relojBusqueda_.setSingleShot(true);
    relojBusqueda_.setInterval(200);
    connect(&relojBusqueda_, &QTimer::timeout, this, &Ventana::refrescarBiblioteca);
    connect(buscador, &QLineEdit::textChanged, this, [this] { relojBusqueda_.start(); });
    botonMenuBiblioteca_ = interfaz::hijo<QPushButton>(ui, QStringLiteral("botonMenuBiblioteca"));
    connect(botonMenuBiblioteca_, &QPushButton::clicked, this, &Ventana::menuBiblioteca);
    estadoBiblioteca_ = interfaz::hijo<QLabel>(ui, QStringLiteral("estadoBiblioteca"));

    // Secciones (como en Elisa): una lista a la izquierda que elige qué muestra el panel del medio.
    // Tipos: 1 canciones, 2 álbumes, 3 artistas, 4 carpetas = filas 0-3 de «secciones» y páginas 0-3 de «vistas»
    secciones = interfaz::hijo<QListWidget>(ui, QStringLiteral("secciones"));
    vistas = interfaz::hijo<QStackedWidget>(ui, QStringLiteral("vistas"));
    tituloSeccion = interfaz::hijo<QLabel>(ui, QStringLiteral("tituloSeccion"));
    arbolCanciones = prepararArbol(interfaz::hijo<QTreeWidget>(ui, QStringLiteral("arbolCanciones")));
    const QList<QPair<int, QString>> tipos = {{2, QStringLiteral("Albumes")}, {3, QStringLiteral("Artistas")},
                                              {4, QStringLiteral("Carpetas")}};
    for (const auto &[tipo, sufijo] : tipos) {
        auto *pila = interfaz::hijo<QStackedWidget>(ui, QStringLiteral("pila") + sufijo);
        auto *listaGrupos = interfaz::hijo<QListWidget>(ui, QStringLiteral("lista") + sufijo);
        const int t = tipo;
        connect(listaGrupos, &QListWidget::itemDoubleClicked, this,
                [this, t](QListWidgetItem *item) { abrirGrupo(t, item->data(ROL_RUTA).toString()); });
        connect(listaGrupos, &QWidget::customContextMenuRequested, this,
                [this, t, listaGrupos](const QPoint &punto) { menuGrupo(t, listaGrupos, punto); });
        connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("volver") + sufijo), &QPushButton::clicked, this,
                [this, t] { cerrarGrupo(t); });
        connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("todo") + sufijo), &QPushButton::clicked, this,
                [this, t] { grupoAbiertoHacer(t, true); });
        connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("cola") + sufijo), &QPushButton::clicked, this,
                [this, t] { grupoAbiertoHacer(t, false); });
        auto *titulo = interfaz::hijo<QLabel>(ui, QStringLiteral("titulo") + sufijo);
        auto *arbol = prepararArbol(interfaz::hijo<QTreeWidget>(ui, QStringLiteral("arbol") + sufijo));
        pila->setCurrentIndex(0);
        vistasGrupo.insert(tipo, {pila, listaGrupos, titulo, arbol});
    }
    if (secciones->count() != 4 || vistas->count() != 4)
        throw ErrorInterfaz(QStringLiteral("interfaz/ventana.ui: «secciones» y «vistas» tienen que tener 4 elementos "
                                           "(canciones, álbumes, artistas, carpetas)"));
    connect(secciones, &QListWidget::currentRowChanged, this, &Ventana::cambioSeccion);
    secciones->setCurrentRow(0);
    cambioSeccion(0);

    // Lo de la última vez enseguida; la búsqueda nueva arranca apenas se muestra la ventana
    ponerCanciones(bib::desdeCache(bib::cargarCache(archivoCache())));
    QTimer::singleShot(400, this, &Ventana::buscarMusica);
}

// Qué muestra la biblioteca: 1 canciones, 2 álbumes, 3 artistas, 4 carpetas
int Ventana::seccion() const
{
    return qMax(0, secciones->currentRow()) + 1;
}

void Ventana::cambioSeccion(int fila)
{
    if (fila < 0)
        return;
    vistas->setCurrentIndex(fila);
    // El título del panel es el nombre de la sección, sin el símbolo de adelante
    const QString texto = secciones->item(fila)->text();
    const qsizetype espacio = texto.indexOf(QLatin1Char(' '));
    tituloSeccion->setText(espacio >= 0 ? texto.mid(espacio + 1) : texto);
    refrescarBiblioteca();
}

// Lo que Designer no guarda de las listas de canciones: cómo se reparten las columnas, y las señales
QTreeWidget *Ventana::prepararArbol(QTreeWidget *arbol)
{
    QHeaderView *cabecera = arbol->header();
    cabecera->setStretchLastSection(false);
    cabecera->setSectionResizeMode(0, QHeaderView::Stretch);
    cabecera->setSectionResizeMode(1, QHeaderView::Interactive);
    cabecera->setSectionResizeMode(2, QHeaderView::Interactive);
    cabecera->setSectionResizeMode(3, QHeaderView::ResizeToContents);
    arbol->setColumnWidth(1, 130);
    arbol->setColumnWidth(2, 130);
    connect(arbol, &QTreeWidget::itemDoubleClicked, this, [this, arbol](QTreeWidgetItem *item) { tocarDeArbol(arbol, item); });
    connect(arbol, &QWidget::customContextMenuRequested, this, [this, arbol](const QPoint &p) { menuCanciones(arbol, p); });
    return arbol;
}

QStringList Ventana::raicesActuales() const
{
    const QString prueba = qEnvironmentVariable("D011_BIBLIOTECA");
    if (!prueba.isEmpty()) {
        QStringList r;
        for (const QString &x : prueba.split(QDir::listSeparator(), Qt::SkipEmptyParts))
            if (QFileInfo(x).isDir())
                r.append(bib::limpia(x));
        return r;
    }
    QStringList todas = bib::raicesPorDefecto();
    for (const QString &x : ajustes().value(QStringLiteral("carpetas_extra")).toStringList())
        if (QFileInfo(x).isDir() && !todas.contains(bib::limpia(x)))
            todas.append(bib::limpia(x));
    return todas;
}

QString Ventana::archivoCache() const
{
    QString carpeta = QStandardPaths::writableLocation(QStandardPaths::AppDataLocation);
    if (carpeta.isEmpty())
        carpeta = QDir::homePath();
    return carpeta + QStringLiteral("/biblioteca.json");
}

// Vuelve a recorrer las carpetas en un hilo aparte (la ventana sigue respondiendo)
void Ventana::buscarMusica()
{
    if (indexador && indexador->corriendo()) {
        volverABuscar_ = true;
        return;
    }
    delete indexador;   // el anterior ya terminó
    indexador = new Indexador(raices, archivoCache(), this);
    connect(indexador, &Indexador::avance, this, &Ventana::avanceBiblioteca);
    connect(indexador, &Indexador::listo, this, &Ventana::bibliotecaLista);
    indexador->empezar();
    mostrarEstadoBiblioteca(QStringLiteral("ИНДЕКСАЦИЯ: buscando música…"));
}

void Ventana::avanceBiblioteca(const QString &texto)
{
    mostrarEstadoBiblioteca(texto);
}

void Ventana::bibliotecaLista(const QList<Cancion> &nuevas)
{
    ponerCanciones(nuevas);
    if (volverABuscar_) {
        volverABuscar_ = false;
        QTimer::singleShot(0, this, &Ventana::buscarMusica);
    }
}

void Ventana::ponerCanciones(const QList<Cancion> &nuevas)
{
    canciones = nuevas;
    porRuta.clear();
    for (const Cancion &c : std::as_const(canciones))
        porRuta.insert(bib::norm(c.ruta), c);
    QSettings a = ajustes();
    // La primera vez, las notas de voz de WhatsApp quedan ocultas (se pueden volver a mostrar)
    if (!canciones.isEmpty() && !a.value(QStringLiteral("ocultas_iniciales"), false).toBool()) {
        const QSet<QString> nuevasOcultas = bib::ocultasAlEmpezar(canciones);
        if (!nuevasOcultas.isEmpty()) {
            negra.unite(nuevasOcultas);
            guardarNegra();
        }
        a.setValue(QStringLiteral("ocultas_iniciales"), true);
    }
    refrescarBiblioteca();
    refrescarLista();
}

void Ventana::mostrarEstadoBiblioteca(const QString &extra)
{
    const qsizetype cuantas = bib::visibles(canciones, negra).size();
    const qsizetype ocultas = canciones.size() - cuantas;
    QString texto = QStringLiteral("%1 треков").arg(cuantas);
    if (ocultas)
        texto += QStringLiteral(" · %1 en carpetas ocultas").arg(ocultas);
    if (canciones.isEmpty() && !(indexador && indexador->corriendo()))
        texto = QStringLiteral("No se encontró música. ⋮ → «Buscar música también en…»");
    estadoBiblioteca_->setText(texto + (extra.isEmpty() ? QString() : QStringLiteral("   [%1]").arg(extra)));
}

void Ventana::guardarNegra()
{
    QStringList ordenadas(negra.begin(), negra.end());
    std::sort(ordenadas.begin(), ordenadas.end());
    ajustes().setValue(QStringLiteral("lista_negra"), ordenadas);
}

void Ventana::refrescarBiblioteca()
{
    if (!arbolCanciones || vistasGrupo.isEmpty())   // todavía armando la ventana
        return;
    const bool corriendo = indexador && indexador->corriendo();
    mostrarEstadoBiblioteca(corriendo ? QStringLiteral("ИНДЕКСАЦИЯ…") : QString());
    if (!listaAbierta())
        return;
    const int tipo = seccion();
    const QString texto = buscador->text();
    const QList<Cancion> vis = bib::visibles(canciones, negra);
    if (tipo == 1) {
        llenarArbol(arbolCanciones, bib::buscar(bib::cancionesOrdenadas(vis), texto));
        return;
    }
    const QList<Grupo> grupos = tipo == 2 ? bib::albumes(vis) : tipo == 3 ? bib::artistas(vis) : bib::carpetas(vis, raices);
    QHash<QString, Grupo> porClave;
    for (const Grupo &g : grupos)
        porClave.insert(g.clave, g);
    grupos_.insert(tipo, porClave);
    const VistaGrupo &v = vistasGrupo[tipo];
    const auto abierto = porClave.constFind(abiertos_.value(tipo));
    if (abiertos_.contains(tipo) && abierto != porClave.constEnd()) {
        v.titulo->setText(QStringLiteral("%1  ·  %2").arg(abierto->nombre, abierto->detalle));
        llenarArbol(v.arbol, bib::buscar(abierto->canciones, texto));
        v.pila->setCurrentIndex(1);
        return;
    }
    abiertos_.remove(tipo);
    v.lista->clear();
    for (const Grupo &g : bib::buscarGrupos(grupos, texto)) {
        auto *item = new QListWidgetItem(QStringLiteral("%1\n    %2  ·  %3").arg(g.nombre, g.detalle).arg(g.canciones.size()));
        item->setData(ROL_RUTA, g.clave);
        if (tipo == 4)
            item->setToolTip(QDir::toNativeSeparators(g.canciones.first().carpeta));
        v.lista->addItem(item);
    }
    v.pila->setCurrentIndex(0);
}

void Ventana::llenarArbol(QTreeWidget *arbol, const QList<Cancion> &cs)
{
    arbol->clear();
    const QString actual = lista.isEmpty() ? QString() : bib::norm(lista[indice]);
    QList<QTreeWidgetItem *> items;
    items.reserve(cs.size());
    for (const Cancion &c : cs) {
        auto *item = new QTreeWidgetItem(QStringList{c.tituloVisible(), c.artista.isEmpty() ? QStringLiteral("—") : c.artista,
                                                     c.album, c.duracion ? formatoTiempo(c.duracion) : QString()});
        item->setData(0, ROL_RUTA, c.ruta);
        item->setToolTip(0, QDir::toNativeSeparators(c.ruta));
        item->setTextAlignment(3, Qt::AlignRight | Qt::AlignVCenter);
        if (bib::norm(c.ruta) == actual)
            resaltar(item, true);
        items.append(item);
    }
    arbol->addTopLevelItems(items);
}

void Ventana::resaltar(QTreeWidgetItem *item, bool actual)
{
    for (int col = 0; col < 4; ++col) {
        QFont fuente = item->font(col);
        fuente.setBold(actual);
        item->setFont(col, fuente);
        item->setForeground(col, QColor(actual ? colores::ROJO : colores::TEXTO));
    }
}

// El tema que suena, en rojo en la pestaña que se ve
void Ventana::marcarActualBiblioteca()
{
    if (!listaAbierta())
        return;
    const int tipo = seccion();
    QTreeWidget *arbol = tipo == 1 ? arbolCanciones : vistasGrupo.contains(tipo) ? vistasGrupo[tipo].arbol : nullptr;
    if (!arbol)
        return;
    const QString actual = lista.isEmpty() ? QString() : bib::norm(lista[indice]);
    for (int i = 0; i < arbol->topLevelItemCount(); ++i) {
        QTreeWidgetItem *item = arbol->topLevelItem(i);
        resaltar(item, bib::norm(item->data(0, ROL_RUTA).toString()) == actual);
    }
}

void Ventana::abrirGrupo(int tipo, const QString &clave)
{
    abiertos_.insert(tipo, clave);
    refrescarBiblioteca();
}

void Ventana::cerrarGrupo(int tipo)
{
    abiertos_.remove(tipo);
    refrescarBiblioteca();
}

void Ventana::grupoAbiertoHacer(int tipo, bool cargar)
{
    if (!abiertos_.contains(tipo))
        return;
    const auto grupos = grupos_.value(tipo);
    const auto it = grupos.constFind(abiertos_.value(tipo));
    if (it == grupos.constEnd())
        return;
    QStringList rutas;
    for (const Cancion &c : it->canciones)
        rutas.append(c.ruta);
    if (cargar)
        cargarRutas(rutas);
    else
        agregarRutas(rutas);
}

void Ventana::irAlBuscador()
{
    if (!listaAbierta())
        mostrarLista(true);
    buscador->setFocus();
    buscador->selectAll();
}

void Ventana::escape()
{
    if (!buscador->text().isEmpty())
        buscador->clear();
    else if (abiertos_.contains(seccion()))
        cerrarGrupo(seccion());
    setFocus();
}

// Doble clic en una canción: suena la lista que se ve, desde esa canción
void Ventana::tocarDeArbol(QTreeWidget *arbol, QTreeWidgetItem *item)
{
    if (!item)
        return;
    QStringList rutas;
    for (int i = 0; i < arbol->topLevelItemCount(); ++i) {
        const QString r = arbol->topLevelItem(i)->data(0, ROL_RUTA).toString();
        if (QFileInfo(r).isFile())
            rutas.append(r);
    }
    const QString elegida = item->data(0, ROL_RUTA).toString();
    if (rutas.contains(elegida))
        cargarRutas(rutas, true, int(rutas.indexOf(elegida)));
}

void Ventana::menuCanciones(QTreeWidget *arbol, const QPoint &punto)
{
    QTreeWidgetItem *item = arbol->itemAt(punto);
    if (!item)
        return;
    if (!item->isSelected()) {
        arbol->clearSelection();
        item->setSelected(true);
    }
    QStringList rutas;
    for (QTreeWidgetItem *i : arbol->selectedItems())
        rutas.append(i->data(0, ROL_RUTA).toString());
    const QString carpeta = bib::carpetaDe(item->data(0, ROL_RUTA).toString());
    QMenu menu(this);
    menu.addAction(QStringLiteral("Reproducir"), this, [this, rutas] { cargarRutas(rutas); });
    menu.addAction(QStringLiteral("Reproducir después"), this, [this, rutas] { reproducirDespues(rutas); });
    menu.addAction(QStringLiteral("Agregar a la cola"), this, [this, rutas] { agregarRutas(rutas); });
    menu.addSeparator();
    menu.addAction(QStringLiteral("Borrar del disco…"), this, [this, rutas] { borrarDelDisco(rutas); });
    menu.addAction(QStringLiteral("Ocultar carpeta…"), this, [this, carpeta] { ocultarCarpeta(carpeta); });
    menu.addAction(QStringLiteral("Abrir la carpeta"), this,
                   [carpeta] { QDesktopServices::openUrl(QUrl::fromLocalFile(carpeta)); });
    menu.exec(arbol->viewport()->mapToGlobal(punto));
}

void Ventana::menuGrupo(int tipo, QListWidget *listaGrupos, const QPoint &punto)
{
    QListWidgetItem *item = listaGrupos->itemAt(punto);
    if (!item)
        return;
    const auto grupos = grupos_.value(tipo);
    const auto it = grupos.constFind(item->data(ROL_RUTA).toString());
    if (it == grupos.constEnd())
        return;
    const Grupo grupo = *it;
    QStringList rutas;
    for (const Cancion &c : grupo.canciones)
        rutas.append(c.ruta);
    QMenu menu(this);
    menu.addAction(QStringLiteral("Abrir"), this, [this, tipo, grupo] { abrirGrupo(tipo, grupo.clave); });
    menu.addAction(QStringLiteral("Reproducir"), this, [this, rutas] { cargarRutas(rutas); });
    menu.addAction(QStringLiteral("Reproducir después"), this, [this, rutas] { reproducirDespues(rutas); });
    menu.addAction(QStringLiteral("Agregar a la cola"), this, [this, rutas] { agregarRutas(rutas); });
    if (tipo == 4) {
        const QString carpeta = grupo.canciones.first().carpeta;
        menu.addSeparator();
        menu.addAction(QStringLiteral("Ocultar carpeta…"), this, [this, carpeta] { ocultarCarpeta(carpeta); });
        menu.addAction(QStringLiteral("Abrir la carpeta"), this,
                       [carpeta] { QDesktopServices::openUrl(QUrl::fromLocalFile(carpeta)); });
    }
    menu.exec(listaGrupos->viewport()->mapToGlobal(punto));
}

void Ventana::menuGeneral()
{
    QMenu menu(this);
    menu.addAction(QStringLiteral("Ver la introducción"), this, [this] { mostrarIntro(); });
    menu.addAction(QStringLiteral("Acerca de D011"), this, [this] { acercaDe(); });
    menu.exec(botonMenu_->mapToGlobal(botonMenu_->rect().bottomLeft()));
}

QMap<QString, QList<QWidget *>> Ventana::partesIntro() const
{
    return {
        {QStringLiteral("abrir"), {botonAbrir}},
        {QStringLiteral("reproducir"), {botonReproducir_}},
        {QStringLiteral("pausa"), {botonPausa_}},
        {QStringLiteral("stop"), {botonStop_}},
        {QStringLiteral("anterior"), {botonAnterior_}},
        {QStringLiteral("siguiente"), {botonSiguiente_}},
        {QStringLiteral("barra"), {barra}},
        {QStringLiteral("lista"), {botonLista_}},
        {QStringLiteral("aleatorio"), {botonAleatorio_}},
        {QStringLiteral("repetir"), {botonRepetir}},
        {QStringLiteral("volumen"), {etiquetaVolumen_, volumen, valorVolumen_}},
        {QStringLiteral("secciones"), {panelSecciones_}},
        {QStringLiteral("biblioteca"), {panelBiblioteca_}},
        {QStringLiteral("cola"), {panelCola_}},
        {QStringLiteral("menu"), {botonMenu_}},
    };
}

void Ventana::mostrarIntro()
{
    if (intro)
        return;
    const auto partes = partesIntro();
    QList<PasoIntro> pasos;
    for (const PasoTexto &p : PASOS_INTRO) {
        QList<QWidget *> widgets;
        for (const QString &clave : p.claves)
            widgets += partes.value(clave);
        // Lo que no está a la vista (el panel cerrado) no se explica
        const bool alguno = std::any_of(widgets.begin(), widgets.end(), [](QWidget *w) { return w->isVisible(); });
        if (p.claves.isEmpty() || alguno)
            pasos.append({widgets, p.texto});
    }
    QString avatar = interfaz::buscarImagen(QStringLiteral("icono"));
    if (avatar.isEmpty())
        avatar = interfaz::buscarImagen(QStringLiteral("portada"));
    intro = new IntroDoll(this, pasos, avatar.isEmpty() ? QPixmap() : QPixmap(avatar), [this] { introTerminada(); });
    intro->empezar();
}

void Ventana::introTerminada()
{
    intro = nullptr;
    ajustes().setValue(QStringLiteral("intro_vista"), INTRO_REVISION);
    setFocus();
}

bool Ventana::introPendiente() const
{
    // «intro_vista» era true/false en la 1.5.0 (= revisión 1); si la introducción cambia mucho (como con
    // los paneles de la 1.6.0), se sube INTRO_REVISION y vuelve a salir una vez
    const QString visto = ajustes().value(QStringLiteral("intro_vista"), QStringLiteral("0")).toString().toLower();
    bool esNumero = false;
    const int numero = visto.toInt(&esNumero);
    const int revision = visto == QLatin1String("true") ? 1 : esNumero ? numero : 0;
    return revision < INTRO_REVISION;
}

void Ventana::acercaDe()
{
    QMessageBox caja(this);
    caja.setWindowTitle(QStringLiteral("Acerca de D011"));
    caja.setText(QStringLiteral("D011 %1").arg(QString::fromLatin1(VERSION_D011)));
    caja.setInformativeText(CREDITOS);
    caja.setIconPixmap(windowIcon().pixmap(64, 64));
    caja.exec();
}

void Ventana::paintEvent(QPaintEvent *)
{
    // Negro y, encima, la imagen de fondo apagada, cubriendo toda la ventana sin deformarse
    QPainter pintor(this);
    pintor.fillRect(rect(), QColor(colores::NEGRO));
    if (fondo_.isNull())
        return;
    const qreal escala = devicePixelRatioF();
    const QSize tam = size() * escala;
    if (fondoEscalado_.size() != tam) {
        const QPixmap escalada = fondo_.scaled(tam, Qt::KeepAspectRatioByExpanding, Qt::SmoothTransformation);
        const int x = (escalada.width() - tam.width()) / 2;
        const int y = (escalada.height() - tam.height()) / 2;
        fondoEscalado_ = escalada.copy(x, y, tam.width(), tam.height());
        fondoEscalado_.setDevicePixelRatio(escala);
    }
    pintor.setOpacity(colores::ALFA_FONDO);
    pintor.drawPixmap(0, 0, fondoEscalado_);
}

void Ventana::menuBiblioteca()
{
    QMenu menu(this);
    menu.addAction(QStringLiteral("Carpetas ocultas…"), this, [this] { verOcultas(); });
    menu.addAction(QStringLiteral("Volver a buscar música"), this, [this] { buscarMusica(); });
    menu.addAction(QStringLiteral("Buscar música también en…"), this, [this] { agregarCarpetaBiblioteca(); });
    const QStringList extra = ajustes().value(QStringLiteral("carpetas_extra")).toStringList();
    if (!extra.isEmpty()) {
        QMenu *sacar = menu.addMenu(QStringLiteral("Dejar de buscar en"));
        for (const QString &carpeta : extra)
            sacar->addAction(QDir::toNativeSeparators(carpeta), this, [this, carpeta] { sacarCarpetaBiblioteca(carpeta); });
    }
    menu.exec(botonMenuBiblioteca_->mapToGlobal(botonMenuBiblioteca_->rect().bottomLeft()));
}

void Ventana::agregarCarpetaBiblioteca()
{
    const QString carpeta = QFileDialog::getExistingDirectory(this, QStringLiteral("Buscar música también en esta carpeta"));
    if (carpeta.isEmpty())
        return;
    QSettings a = ajustes();
    QStringList extra = a.value(QStringLiteral("carpetas_extra")).toStringList();
    if (!extra.contains(carpeta))
        a.setValue(QStringLiteral("carpetas_extra"), extra << carpeta);
    raices = raicesActuales();
    buscarMusica();
}

void Ventana::sacarCarpetaBiblioteca(const QString &carpeta)
{
    QSettings a = ajustes();
    QStringList extra = a.value(QStringLiteral("carpetas_extra")).toStringList();
    extra.removeAll(carpeta);
    a.setValue(QStringLiteral("carpetas_extra"), extra);
    raices = raicesActuales();
    buscarMusica();
}

void Ventana::ocultarCarpeta(const QString &carpeta)
{
    const QStringList opciones = bib::ancestros(carpeta, raices);
    if (opciones.isEmpty())
        return;
    QList<QPair<QString, QString>> pares;
    for (const QString &r : opciones)
        pares.append({r, bib::rutaVisible(r, raices)});
    DialogoOcultar dialogo(this, pares);
    if (dialogo.exec() == QDialog::Accepted) {
        negra.insert(dialogo.elegida());
        guardarNegra();
        refrescarBiblioteca();
    }
}

void Ventana::verOcultas()
{
    DialogoOcultas dialogo(
        this,
        [this] {
            QStringList ordenadas(negra.begin(), negra.end());
            std::sort(ordenadas.begin(), ordenadas.end());
            QList<QPair<QString, QString>> pares;
            for (const QString &r : ordenadas)
                pares.append({r, bib::rutaVisible(r, raices)});
            return pares;
        },
        [this](const QString &carpeta) { mostrarCarpeta(carpeta); });
    dialogo.exec();
}

void Ventana::mostrarCarpeta(const QString &carpeta)
{
    negra.remove(carpeta);
    guardarNegra();
    refrescarBiblioteca();
}

// Los pone justo después del tema actual (también con aleatorio: suenan a continuación)
void Ventana::reproducirDespues(const QStringList &entrada)
{
    const QStringList rutas = expandirRutas(entrada);
    if (rutas.isEmpty())
        return;
    if (lista.isEmpty()) {
        cargarRutas(rutas);
        return;
    }
    const int desde = indice + 1;
    const int n = int(rutas.size());
    for (int i = 0; i < n; ++i)
        lista.insert(desde + i, rutas[i]);
    QList<int> nuevo;
    for (int i : std::as_const(orden))
        nuevo.append(i >= desde ? i + n : i);
    const int p = int(nuevo.indexOf(indice));
    QList<int> resultado = nuevo.mid(0, p + 1);
    for (int i = desde; i < desde + n; ++i)
        resultado.append(i);
    resultado += nuevo.mid(p + 1);
    orden = resultado;
    posOrden = p;
    refrescarLista();
    actualizarVisor();
}

// ------------------------------------------------------------------------------ ajustes que se recuerdan

QSettings Ventana::ajustes()
{
    return QSettings(QStringLiteral("D011"), QStringLiteral("D011"));
}

void Ventana::cargarAjustes()
{
    QSettings a = ajustes();
    volumen->setValue(a.value(QStringLiteral("volumen"), 70).toInt());
    aleatorio = a.value(QStringLiteral("aleatorio"), false).toBool();
    const QString r = a.value(QStringLiteral("repetir"), QStringLiteral("no")).toString();
    repetir = REPETIR.contains(r) ? r : QStringLiteral("no");
    mostrarModos();
    // En las versiones con pestañas la 0 era la cola (ahora está siempre a la vista, en su panel)
    secciones->setCurrentRow(qBound(1, a.value(QStringLiteral("pestana"), 1).toInt(), 4) - 1);
    // Desde la 1.3.0 el panel (con la biblioteca) arranca abierto
    if (a.value(QStringLiteral("lista_visible"), true).toBool())
        mostrarLista(true, false);
    const QByteArray geometria = a.value(QStringLiteral("geometria")).toByteArray();
    if (geometria.isEmpty() || !restoreGeometry(geometria))
        resize(listaAbierta() ? 980 : 620, qMax(sizeHint().height(), listaAbierta() ? 720 : 0));
    // Los tamaños de las partes (divisores). La primera vez con los tres paneles, la ventana de antes
    // (620 de ancho) queda angosta: se ensancha
    const QVariant principal = a.value(QStringLiteral("divisor_principal"));
    const QVariant paneles = a.value(QStringLiteral("divisor_paneles"));
    if (principal.isValid() && paneles.isValid()) {
        divisorPrincipal->restoreState(principal.toByteArray());
        panel->restoreState(paneles.toByteArray());
    } else {
        panel->setSizes({150, 520, 300});
        if (listaAbierta() && width() < 980)
            resize(980, height());
    }
}

// Vuelve a cargar la lista de la última vez (sin reproducir), si los archivos siguen ahí
void Ventana::restaurarLista()
{
    QSettings a = ajustes();
    QStringList rutas;
    for (const QString &r : a.value(QStringLiteral("lista")).toStringList())
        if (QFileInfo(r).isFile())
            rutas.append(bib::limpia(r));
    if (rutas.isEmpty())
        return;
    const QString actual = bib::limpia(a.value(QStringLiteral("actual")).toString());
    const int indiceGuardado = rutas.contains(actual) ? int(rutas.indexOf(actual)) : 0;
    const qint64 posicion = rutas.contains(actual) ? a.value(QStringLiteral("posicion"), 0).toLongLong() : 0;
    cargarRutas(rutas, false, indiceGuardado, posicion);
}

void Ventana::guardarAjustes()
{
    QSettings a = ajustes();
    a.setValue(QStringLiteral("volumen"), volumen->value());
    a.setValue(QStringLiteral("aleatorio"), aleatorio);
    a.setValue(QStringLiteral("repetir"), repetir);
    a.setValue(QStringLiteral("lista_visible"), listaAbierta());
    a.setValue(QStringLiteral("pestana"), seccion());
    a.setValue(QStringLiteral("geometria"), saveGeometry());
    // Con los paneles ocultos, el divisor de arriba les daría tamaño 0: se guarda el de antes de ocultarlos
    if (listaAbierta())
        a.setValue(QStringLiteral("divisor_principal"), divisorPrincipal->saveState());
    else if (antesDeOcultar_)
        a.setValue(QStringLiteral("divisor_principal"), antesDeOcultar_->second);
    a.setValue(QStringLiteral("divisor_paneles"), panel->saveState());
    a.setValue(QStringLiteral("lista"), lista);
    a.setValue(QStringLiteral("actual"), lista.isEmpty() ? QString() : lista[indice]);
    a.setValue(QStringLiteral("posicion"), lista.isEmpty() ? 0 : player->position());
    a.sync();
}

void Ventana::closeEvent(QCloseEvent *evento)
{
    if (indexador)
        indexador->cancelar();
    guardarAjustes();
    soltarTeclasGlobales();
    QWidget::closeEvent(evento);
}

// ------------------------------------------------------------------------------ teclas multimedia en Windows

void Ventana::showEvent(QShowEvent *evento)
{
    QWidget::showEvent(evento);
#ifdef Q_OS_WIN
    if (teclasGlobales_.isEmpty())
        registrarTeclasGlobales();
#endif
}

// Las teclas multimedia andan aunque D011 esté minimizado o atrás. Si otro programa ya las tomó
// (Spotify, por ejemplo), quedan solo con la ventana adelante.
void Ventana::registrarTeclasGlobales()
{
#ifdef Q_OS_WIN
    const HWND hwnd = reinterpret_cast<HWND>(winId());
    const QList<std::tuple<int, UINT, std::function<void()>>> teclas = {
        {1, VK_MEDIA_PLAY_PAUSE, [this] { alternar(); }},
        {2, VK_MEDIA_NEXT_TRACK, [this] { siguiente(false); }},
        {3, VK_MEDIA_PREV_TRACK, [this] { anterior(false); }},
        {4, VK_MEDIA_STOP, [this] { detener(false); }},
    };
    for (const auto &[numero, tecla, accion] : teclas)
        if (RegisterHotKey(hwnd, numero, MOD_NOREPEAT, tecla))
            teclasGlobales_.insert(numero, accion);
#endif
}

void Ventana::soltarTeclasGlobales()
{
#ifdef Q_OS_WIN
    const HWND hwnd = reinterpret_cast<HWND>(winId());
    for (auto it = teclasGlobales_.cbegin(); it != teclasGlobales_.cend(); ++it)
        UnregisterHotKey(hwnd, it.key());
#endif
    teclasGlobales_.clear();
}

#ifdef Q_OS_WIN
bool Ventana::nativeEvent(const QByteArray &tipo, void *mensaje, qintptr *resultado)
{
    if (!teclasGlobales_.isEmpty() && tipo == "windows_generic_MSG") {
        const MSG *msg = static_cast<const MSG *>(mensaje);
        if (msg->message == WM_HOTKEY && teclasGlobales_.contains(int(msg->wParam))) {
            teclasGlobales_.value(int(msg->wParam))();
            *resultado = 0;
            return true;
        }
    }
    return QWidget::nativeEvent(tipo, mensaje, resultado);
}
#endif
