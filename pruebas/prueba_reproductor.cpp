// Pruebas de D011 sin ventana visible y en silencio (volumen 0 mientras suena).
//
// Uso (Linux): cmake --build build && ctest --test-dir build --output-on-failure
//   o directo: QT_QPA_PLATFORM=offscreen build/prueba_reproductor [--captura ARCHIVO.png]
// Necesita ffmpeg en el PATH (genera tonos de prueba en una carpeta temporal). Usa una configuración aparte
// (no toca la tuya) y sale con código 1 si algo falla.
#include "biblioteca.h"
#include "controles.h"
#include "interfaz.h"
#include "introdoll.h"
#include "ventana.h"

#include <QApplication>
#include <QBuffer>
#include <QJsonObject>
#include <QDir>
#include <QElapsedTimer>
#include <QFile>
#include <QFileInfo>
#include <QImage>
#include <QLabel>
#include <QLineEdit>
#include <QListWidget>
#include <QMediaPlayer>
#include <QProcess>
#include <QPushButton>
#include <QRandomGenerator>
#include <QSlider>
#include <QSplitter>
#include <QStackedWidget>
#include <QTemporaryDir>
#include <QTest>
#include <QThread>
#include <QTreeWidget>
#include <QUrl>

#include <fileref.h>
#include <tag.h>
#include <tpropertymap.h>
#include <tvariant.h>

#include <algorithm>
#include <cstdio>

namespace {

QStringList resultados;

void ok(bool condicion, const QString &mensaje)
{
    resultados.append((condicion ? QStringLiteral("OK  ") : QStringLiteral("MAL ")) + mensaje);
}

void tono(const QString &salida, int frecuencia, int segundos, const QStringList &extra = {})
{
    QStringList args{QStringLiteral("-nostdin"), QStringLiteral("-loglevel"), QStringLiteral("error"), QStringLiteral("-y"),
                     QStringLiteral("-f"), QStringLiteral("lavfi"), QStringLiteral("-i"),
                     QStringLiteral("sine=frequency=%1:duration=%2").arg(frecuencia).arg(segundos)};
    args << extra << salida;
    if (QProcess::execute(QStringLiteral("ffmpeg"), args) != 0) {
        std::fprintf(stderr, "ffmpeg falló con %s\n", qPrintable(salida));
        std::exit(2);
    }
}

QByteArray png(const QString &color)
{
    QImage imagen(200, 200, QImage::Format_RGB32);
    imagen.fill(QColor(color));
    QByteArray datos;
    QBuffer buffer(&datos);
    buffer.open(QIODevice::WriteOnly);
    imagen.save(&buffer, "PNG");
    return datos;
}

// Título, artista y tapa con TagLib (como hacía mutagen en la versión en Python)
void etiquetar(const QString &ruta, const QString &titulo, const QString &artista, const QByteArray &tapa)
{
    TagLib::FileRef f(QFile::encodeName(ruta).constData());
    f.tag()->setTitle(TagLib::String(titulo.toStdString(), TagLib::String::UTF8));
    f.tag()->setArtist(TagLib::String(artista.toStdString(), TagLib::String::UTF8));
    TagLib::VariantMap foto;
    foto.insert("data", TagLib::ByteVector(tapa.constData(), unsigned(tapa.size())));
    foto.insert("mimeType", TagLib::String("image/png"));
    foto.insert("pictureType", TagLib::String("Front Cover"));
    f.file()->setComplexProperties("PICTURE", {foto});
    f.save();
}

QString base(const QString &ruta)
{
    return QFileInfo(ruta).fileName();
}

QStringList bases(const QStringList &rutas)
{
    QStringList r;
    for (const QString &x : rutas)
        r.append(base(x));
    return r;
}

QString lista(const QStringList &l)
{
    return QStringLiteral("[") + l.join(QStringLiteral(", ")) + QStringLiteral("]");
}

QString numeros(const QList<int> &l)
{
    QStringList t;
    for (int x : l)
        t.append(QString::number(x));
    return lista(t);
}

double maximo(const QList<double> &l)
{
    return l.isEmpty() ? 0 : *std::max_element(l.begin(), l.end());
}

}  // namespace

int main(int argc, char *argv[])
{
    QTemporaryDir temporal(QDir::tempPath() + QStringLiteral("/d011-prueba-XXXXXX"));
    const QString D = temporal.path();
    QString captura;
    for (int i = 1; i + 1 < argc; ++i)
        if (QByteArray(argv[i]) == "--captura")
            captura = QString::fromLocal8Bit(argv[i + 1]);
    qputenv("QT_QPA_PLATFORM", "offscreen");
    qputenv("XDG_CONFIG_HOME", (D + QStringLiteral("/config")).toUtf8());   // QSettings aparte
    qputenv("XDG_DATA_HOME", (D + QStringLiteral("/datos")).toUtf8());      // caché de la biblioteca aparte
    QDir::setCurrent(D);

    const QString M = D + QStringLiteral("/musica");
    QDir().mkpath(M + QStringLiteral("/sub"));
    tono(M + QStringLiteral("/1 uno.mp3"), 440, 8);
    etiquetar(M + QStringLiteral("/1 uno.mp3"), QStringLiteral("Título Uno"), QStringLiteral("Artista A"), png(QStringLiteral("red")));
    tono(M + QStringLiteral("/2 dos.m4a"), 660, 3, {QStringLiteral("-c:a"), QStringLiteral("aac")});
    etiquetar(M + QStringLiteral("/2 dos.m4a"), QStringLiteral("Título Dos"), QStringLiteral("Artista B"), png(QStringLiteral("blue")));
    tono(M + QStringLiteral("/10 diez.wma"), 880, 3,
         {QStringLiteral("-c:a"), QStringLiteral("wmav2"), QStringLiteral("-metadata"), QStringLiteral("title=Título Diez"),
          QStringLiteral("-metadata"), QStringLiteral("artist=Artista C")});
    tono(M + QStringLiteral("/sub/3 tres.aac"), 550, 3, {QStringLiteral("-c:a"), QStringLiteral("aac")});
    {
        QFile notas(M + QStringLiteral("/notas.txt"));
        (void)notas.open(QIODevice::WriteOnly);
        notas.write("no es audio");
        QFile roto(M + QStringLiteral("/sub/roto.flac"));
        (void)roto.open(QIODevice::WriteOnly);
        QByteArray azar(4000, 0);
        for (char &c : azar)
            c = char(QRandomGenerator::global()->bounded(256));
        roto.write(azar);
    }
    // Otra carpeta para la biblioteca, con notas de voz de WhatsApp (arrancan ocultas)
    const QString O = D + QStringLiteral("/otra");
    const QString VOZ = O + QStringLiteral("/WhatsApp/Media/WhatsApp Voice Notes/202648");
    QDir().mkpath(VOZ);
    tono(VOZ + QStringLiteral("/PTT-1.opus"), 300, 2, {QStringLiteral("-c:a"), QStringLiteral("libopus")});
    QDir().mkpath(O + QStringLiteral("/.oculta"));
    tono(O + QStringLiteral("/.oculta/no.mp3"), 300, 1);   // carpeta oculta: no se busca ahí
    qputenv("D011_BIBLIOTECA", (M + QDir::listSeparator() + O).toUtf8());

    QApplication app(argc, argv);
    app.setApplicationName(QStringLiteral("D011"));
    app.setStyleSheet(interfaz::estilo());
    using Est = QMediaPlayer::PlaybackState;

    Ventana w;
    w.volumen->setValue(0);
    w.show();
    w.activateWindow();
    (void)QTest::qWaitForWindowExposed(&w);
    QTest::qWait(200);
    auto nombre = [&w] { return base(w.player->source().toLocalFile()); };

    // a) carpetas: orden natural, subcarpetas, filtra lo que no es audio
    {
        QStringList relativas;
        for (const QString &x : expandirRutas({M}))
            relativas.append(QDir(M).relativeFilePath(x));
        ok(relativas == QStringList{QStringLiteral("1 uno.mp3"), QStringLiteral("2 dos.m4a"), QStringLiteral("10 diez.wma"),
                                    QStringLiteral("sub/3 tres.aac"), QStringLiteral("sub/roto.flac")},
           QStringLiteral("carpeta expandida en orden: ") + lista(relativas));
    }

    // b) cargar la carpeta: suena el primero con título/artista y carátula
    w.cargarRutas({M});
    QTest::qWait(1500);
    ok(w.player->playbackState() == Est::PlayingState && nombre() == QLatin1String("1 uno.mp3"),
       QStringLiteral("suena el primero (%1)").arg(nombre()));
    ok(w.pantalla->text().contains(QStringLiteral("Título Uno")) && w.pantalla->text().contains(QStringLiteral("Artista A")),
       QStringLiteral("visor con título y artista (mp3)"));
    auto color = [&w] { return w.portada->pixmap().toImage().pixelColor(55, 55).name(); };
    ok(color() == QLatin1String("#ff0000"), QStringLiteral("carátula del mp3 (%1)").arg(color()));

    // j) visualizador con un tono de 440 Hz
    QTest::qWait(800);
    {
        const QList<double> niveles = w.visualizador->niveles();
        const double m = maximo(niveles);
        ok(m > 0.4, QStringLiteral("visualizador se mueve (máximo %1, banda %2)").arg(m, 0, 'f', 2).arg(niveles.indexOf(m)));
    }

    // c) barra de progreso: rango, clic al 75 %
    ok(qAbs(w.barra->maximum() - 8000) < 300, QStringLiteral("barra con la duración (%1 ms)").arg(w.barra->maximum()));
    QTest::mouseClick(w.barra, Qt::LeftButton, Qt::NoModifier, QPoint(int(w.barra->width() * 0.75), w.barra->height() / 2));
    QTest::qWait(500);
    ok(5300 < w.player->position() && w.player->position() < 6800,
       QStringLiteral("clic en la barra al 75 % → %1 ms").arg(w.player->position()));

    // d) teclas
    QTest::keyClick(&w, Qt::Key_Left);
    QTest::qWait(400);
    ok(500 < w.player->position() && w.player->position() < 2300, QStringLiteral("← retrocede 5 s → %1 ms").arg(w.player->position()));
    QTest::keyClick(&w, Qt::Key_Space);
    QTest::qWait(300);
    ok(w.player->playbackState() == Est::PausedState, QStringLiteral("Espacio pausa"));
    QTest::qWait(1000);
    ok(maximo(w.visualizador->niveles()) < 0.05,
       QStringLiteral("en pausa las barras bajan (%1)").arg(maximo(w.visualizador->niveles()), 0, 'f', 2));
    QTest::keyClick(&w, Qt::Key_Space);
    QTest::qWait(300);
    ok(w.player->playbackState() == Est::PlayingState, QStringLiteral("Espacio sigue"));
    QTest::keyClick(&w, Qt::Key_Right, Qt::ControlModifier);
    QTest::qWait(1200);
    ok(nombre() == QLatin1String("2 dos.m4a"), QStringLiteral("Ctrl+→ pasa al siguiente (%1)").arg(nombre()));
    ok(w.pantalla->text().contains(QStringLiteral("Título Dos")) && w.pantalla->text().contains(QStringLiteral("Artista B")),
       QStringLiteral("visor con título y artista (m4a)"));
    ok(color() == QLatin1String("#0000ff"), QStringLiteral("carátula del m4a (%1)").arg(color()));
    QTest::keyClick(&w, Qt::Key_MediaNext);
    QTest::qWait(1200);
    ok(nombre() == QLatin1String("10 diez.wma"), QStringLiteral("tecla multimedia ⏭ (%1)").arg(nombre()));
    ok(w.pantalla->text().contains(QStringLiteral("Título Diez")),
       QStringLiteral("título del wma: ") + w.pantalla->text().section(QLatin1Char('\n'), 0, 0));
    QTest::keyClick(&w, Qt::Key_Left, Qt::ControlModifier);
    QTest::qWait(1200);
    ok(nombre() == QLatin1String("2 dos.m4a"), QStringLiteral("Ctrl+← vuelve (%1)").arg(nombre()));
    QTest::keyClick(&w, Qt::Key_MediaTogglePlayPause);
    QTest::qWait(300);
    ok(w.player->playbackState() == Est::PausedState, QStringLiteral("tecla multimedia ▶︎⏸ pausa"));
    w.player->stop();
    QTest::qWait(200);
    QTest::keyClick(&w, Qt::Key_Up);
    QTest::keyClick(&w, Qt::Key_Up);
    ok(w.volumen->value() == 10, QStringLiteral("↑ sube el volumen (detenido): %1").arg(w.volumen->value()));
    QTest::keyClick(&w, Qt::Key_Down);
    QTest::keyClick(&w, Qt::Key_Down);
    QTest::keyClick(&w, Qt::Key_Down);
    ok(w.volumen->value() == 0, QStringLiteral("↓ baja el volumen: %1").arg(w.volumen->value()));

    // g) lista (desde la 1.3.0 el panel arranca abierto)
    ok(w.listaAbierta(), QStringLiteral("el panel arranca abierto"));
    QTest::keyClick(&w, Qt::Key_L);
    QTest::qWait(100);
    ok(!w.listaAbierta(), QStringLiteral("L oculta el panel"));
    QTest::keyClick(&w, Qt::Key_L);
    QTest::qWait(200);
    ok(w.listaAbierta() && w.panelLista->count() == 5, QStringLiteral("L muestra la lista (%1 temas)").arg(w.panelLista->count()));
    ok(w.panelLista->item(1)->text().startsWith(QStringLiteral("▶")) &&
           w.panelLista->item(1)->text().contains(QStringLiteral("Artista B — Título Dos")),
       QStringLiteral("tema actual marcado: %1").arg(w.panelLista->item(1)->text()));
    w.tocarFila(3);
    QTest::qWait(1200);
    ok(nombre() == QLatin1String("3 tres.aac"), QStringLiteral("doble clic (fila 3) → %1").arg(nombre()));
    w.panelLista->model()->moveRow(QModelIndex(), 3, QModelIndex(), 0);
    QTest::qWait(200);
    ok(base(w.lista[0]) == QLatin1String("3 tres.aac") && w.indice == 0,
       QStringLiteral("reordenar sigue al tema actual (indice %1, %2)").arg(w.indice).arg(lista(bases(w.lista))));
    w.panelLista->clearSelection();
    w.panelLista->item(4)->setSelected(true);
    QTest::keyClick(&w, Qt::Key_Delete);
    QTest::qWait(200);
    ok(w.lista.size() == 4 && std::none_of(w.lista.begin(), w.lista.end(), [](const QString &x) { return x.contains(QStringLiteral("roto")); }),
       QStringLiteral("Supr quita el elegido (%1)").arg(lista(bases(w.lista))));

    // e) aleatorio: recorre todos sin repetir
    w.player->stop();
    QTest::keyClick(&w, Qt::Key_S);
    QTest::qWait(100);
    {
        QList<int> ordenado = w.orden;
        std::sort(ordenado.begin(), ordenado.end());
        ok(w.aleatorio && ordenado == QList<int>{0, 1, 2, 3} && w.orden[0] == w.indice,
           QStringLiteral("S activa aleatorio, orden %1").arg(numeros(w.orden)));
        QList<int> vistos{w.indice};
        for (int i = 0; i < 3; ++i) {
            w.avanzar(1);
            vistos.append(w.indice);
        }
        QList<int> v = vistos;
        std::sort(v.begin(), v.end());
        ok(v == QList<int>{0, 1, 2, 3}, QStringLiteral("aleatorio pasa por todos una vez: %1").arg(numeros(vistos)));
    }
    QTest::keyClick(&w, Qt::Key_S);

    // f) repetir
    QTest::keyClick(&w, Qt::Key_R);
    QTest::keyClick(&w, Qt::Key_R);
    ok(w.repetir == QLatin1String("uno") && w.botonRepetir->text().contains(QStringLiteral("ОДИН")),
       QStringLiteral("R dos veces → repetir uno (%1)").arg(w.botonRepetir->text()));
    {
        int corto = 0;
        for (int i = 0; i < w.lista.size(); ++i)
            if (w.lista[i].endsWith(QStringLiteral("2 dos.m4a")))
                corto = i;
        w.tocarFila(corto);
    }
    QTest::qWait(4200);
    ok(nombre() == QLatin1String("2 dos.m4a") && w.player->playbackState() == Est::PlayingState && w.player->position() < 2500,
       QStringLiteral("repetir uno: vuelve a empezar el mismo (%1, %2 ms)").arg(nombre()).arg(w.player->position()));
    QTest::keyClick(&w, Qt::Key_R);
    ok(w.repetir == QLatin1String("no"), QStringLiteral("R otra vez → no repetir"));
    w.tocarFila(int(w.lista.size()) - 1);
    QTest::qWait(4500);
    ok(w.indice == 0 && w.player->playbackState() != Est::PlayingState,
       QStringLiteral("sin repetir: al terminar queda el primero, parado (%1)").arg(nombre()));
    w.repetir = QStringLiteral("todo");
    w.tocarFila(int(w.lista.size()) - 1);
    QTest::qWait(4500);
    ok(w.indice == 0 && w.player->playbackState() == Est::PlayingState,
       QStringLiteral("repetir todos: del último pasa al primero sonando (%1)").arg(nombre()));
    w.player->stop();

    // h) soltar archivos: reemplaza; con Ctrl agrega
    w.soltar({QUrl::fromLocalFile(M + QStringLiteral("/sub"))}, QPoint(20, 20), Qt::NoModifier);
    QTest::qWait(1000);
    ok(bases(w.lista) == QStringList{QStringLiteral("3 tres.aac"), QStringLiteral("roto.flac")} && nombre() == QLatin1String("3 tres.aac"),
       QStringLiteral("soltar carpeta reemplaza: %1").arg(lista(bases(w.lista))));
    w.soltar({QUrl::fromLocalFile(M + QStringLiteral("/1 uno.mp3"))}, QPoint(20, 20), Qt::ControlModifier);
    QTest::qWait(200);
    ok(w.lista.size() == 3 && w.lista.last().endsWith(QStringLiteral("1 uno.mp3")), QStringLiteral("soltar con Ctrl agrega al final"));

    // l) error: el roto avisa y salta
    w.tocarFila(1);
    {
        double marcadoA = -1;
        int paso = 0;
        for (; paso < 45; ++paso) {   // mirar cada 200 ms durante 9 s
            QTest::qWait(200);
            // Son bytes al azar: a veces Qt da el error enseguida y a veces lo detecta el vigía («¿dañado?»)
            if (marcadoA < 0 && w.pantalla->text().contains(QStringLiteral("ОШИБКА")))
                marcadoA = (paso + 1) * 0.2;
            if (nombre() == QLatin1String("1 uno.mp3"))
                break;
        }
        ok(marcadoA >= 0, QStringLiteral("archivo roto: se marca el error (a los %1 s)").arg(marcadoA, 0, 'f', 1));
        ok(nombre() == QLatin1String("1 uno.mp3"),
           QStringLiteral("archivo roto: después pasa al siguiente (%1, a los %2 s)").arg(nombre()).arg((paso + 1) * 0.2, 0, 'f', 1));
    }

    // i) se acuerda de todo
    w.player->setPosition(4000);
    QTest::qWait(400);
    w.aleatorio = true;
    w.repetir = QStringLiteral("uno");
    w.volumen->setValue(0);
    const qint64 posGuardada = w.player->position();
    w.guardarAjustes();
    w.player->stop();
    auto *w2 = new Ventana;
    w2->show();
    w2->restaurarLista();
    QTest::qWait(1200);
    ok(bases(w2->lista) == bases(w.lista), QStringLiteral("recuerda la lista"));
    ok(base(w2->player->source().toLocalFile()) == QLatin1String("1 uno.mp3") && w2->player->playbackState() != Est::PlayingState,
       QStringLiteral("recuerda el tema (sin reproducir)"));
    ok(qAbs(w2->player->position() - posGuardada) < 600,
       QStringLiteral("recuerda la posición (%1 → %2 ms)").arg(posGuardada).arg(w2->player->position()));
    ok(w2->aleatorio && w2->repetir == QLatin1String("uno") && w2->volumen->value() == 0 && w2->listaAbierta(),
       QStringLiteral("recuerda modos, volumen y lista abierta"));

    // m) biblioteca
    w2->player->stop();
    {
        QElapsedTimer reloj;
        reloj.start();
        while (reloj.elapsed() < 10000 && !(w.indexador && !w.indexador->corriendo() && !w.canciones.isEmpty()))
            QTest::qWait(50);
    }
    {
        QStringList nombres;
        for (const Cancion &c : std::as_const(w.canciones))
            nombres.append(c.nombre);
        nombres.sort();
        QStringList esperados{QStringLiteral("1 uno.mp3"), QStringLiteral("2 dos.m4a"), QStringLiteral("10 diez.wma"),
                              QStringLiteral("3 tres.aac"), QStringLiteral("roto.flac"), QStringLiteral("PTT-1.opus")};
        esperados.sort();
        ok(nombres == esperados, QStringLiteral("biblioteca: encuentra todo menos lo de carpetas ocultas (%1)").arg(lista(nombres)));
    }
    {
        const Cancion uno = w.porRuta.value(bib::norm(M + QStringLiteral("/1 uno.mp3")));
        ok(uno.titulo == QStringLiteral("Título Uno") && uno.artista == QLatin1String("Artista A") && 7000 < uno.duracion &&
               uno.duracion < 9000,
           QStringLiteral("biblioteca: etiquetas y duración (%1, %2, %3 ms)").arg(uno.titulo, uno.artista).arg(uno.duracion));
    }
    ok(std::any_of(w.negra.begin(), w.negra.end(), [](const QString &x) { return x.endsWith(QStringLiteral("WhatsApp Voice Notes")); }),
       QStringLiteral("notas de voz de WhatsApp ocultas al empezar (%1)").arg(lista(QStringList(w.negra.begin(), w.negra.end()))));
    w.secciones->setCurrentRow(0);
    QTest::qWait(100);
    QTreeWidget *arbol = w.arbolCanciones;
    ok(arbol->topLevelItemCount() == 5, QStringLiteral("ТРЕКИ sin las notas de voz (%1)").arg(arbol->topLevelItemCount()));
    w.buscador->setText(QStringLiteral("titulo DOS"));
    QTest::qWait(400);
    ok(arbol->topLevelItemCount() == 1 && arbol->topLevelItem(0)->text(0) == QStringLiteral("Título Dos"),
       QStringLiteral("buscar sin tildes ni mayúsculas"));
    w.buscador->setText(QStringLiteral("artista"));
    QTest::qWait(400);
    ok(arbol->topLevelItemCount() == 3, QStringLiteral("buscar por artista (%1)").arg(arbol->topLevelItemCount()));
    w.buscador->clear();
    QTest::qWait(400);
    w.secciones->setCurrentRow(3);
    QTest::qWait(100);
    const Ventana::VistaGrupo carpetas = w.vistasGrupo[4];
    ok(carpetas.lista->count() == 2, QStringLiteral("ПАПКИ: dos carpetas a la vista (%1)").arg(carpetas.lista->count()));
    w.negra.insert(M + QStringLiteral("/sub"));
    w.refrescarBiblioteca();
    ok(carpetas.lista->count() == 1, QStringLiteral("ocultar una carpeta la saca"));
    w.mostrarCarpeta(M + QStringLiteral("/sub"));
    ok(carpetas.lista->count() == 2, QStringLiteral("mostrarla de nuevo"));
    {
        const QStringList op = bib::ancestros(VOZ, w.raices);
        const QStringList esperados{VOZ, bib::carpetaDe(VOZ), bib::carpetaDe(bib::carpetaDe(VOZ)), O + QStringLiteral("/WhatsApp")};
        QStringList relativas;
        for (const QString &x : op)
            relativas.append(QDir(O).relativeFilePath(x));
        ok(op == esperados, QStringLiteral("niveles para ocultar, sin llegar a la raíz (%1)").arg(lista(relativas)));
    }
    w.abrirGrupo(4, QStringLiteral("carpeta:") + M + QStringLiteral("/sub"));
    ok(carpetas.pila->currentIndex() == 1 && carpetas.arbol->topLevelItemCount() == 2,
       QStringLiteral("abrir una carpeta muestra sus canciones"));
    w.grupoAbiertoHacer(4, true);
    QTest::qWait(800);
    ok(bases(w.lista) == QStringList{QStringLiteral("3 tres.aac"), QStringLiteral("roto.flac")},
       QStringLiteral("▶ TODO carga la carpeta (%1)").arg(lista(bases(w.lista))));
    w.cerrarGrupo(4);
    ok(carpetas.pila->currentIndex() == 0, QStringLiteral("‹ vuelve a la lista de carpetas"));
    w.secciones->setCurrentRow(1);
    QTest::qWait(100);
    ok(w.vistasGrupo[2].lista->count() == 2, QStringLiteral("АЛЬБОМЫ: sin etiqueta, una por carpeta (%1)").arg(w.vistasGrupo[2].lista->count()));
    w.secciones->setCurrentRow(2);
    QTest::qWait(100);
    ok(w.vistasGrupo[3].lista->count() == 4, QStringLiteral("АРТИСТЫ: A, B, C y sin artista (%1)").arg(w.vistasGrupo[3].lista->count()));
    w.secciones->setCurrentRow(0);
    QTest::qWait(100);
    auto buscarDos = [arbol]() -> QTreeWidgetItem * {
        for (int i = 0; i < arbol->topLevelItemCount(); ++i)
            if (arbol->topLevelItem(i)->text(0) == QStringLiteral("Título Dos"))
                return arbol->topLevelItem(i);
        return nullptr;
    };
    w.tocarDeArbol(arbol, buscarDos());
    QTest::qWait(1000);
    ok(nombre() == QLatin1String("2 dos.m4a") && w.lista.size() == 5,
       QStringLiteral("doble clic en ТРЕКИ suena la lista desde ahí (%1, %2)").arg(nombre()).arg(w.lista.size()));
    ok(buscarDos() && buscarDos()->foreground(0).color().name() == QLatin1String("#ff0033"), QStringLiteral("la canción que suena, en rojo en la biblioteca"));
    w.reproducirDespues({M + QStringLiteral("/1 uno.mp3")});
    ok(w.lista.size() == 6 && w.lista[w.indice + 1].endsWith(QStringLiteral("1 uno.mp3")), QStringLiteral("reproducir después: queda a continuación"));
    w.siguiente(false);
    QTest::qWait(800);
    ok(nombre() == QLatin1String("1 uno.mp3"), QStringLiteral("…y es lo que suena después (%1)").arg(nombre()));
    w.aleatorio = true;
    w.rehacerOrden();
    w.reproducirDespues({M + QStringLiteral("/sub/3 tres.aac")});
    w.avanzar(1);
    ok(w.lista[w.indice].endsWith(QStringLiteral("3 tres.aac")), QStringLiteral("reproducir después también con aleatorio"));
    w.aleatorio = false;
    w.player->stop();
    {
        const QJsonObject cache = bib::cargarCache(w.archivoCache());
        ok(cache.size() == 6, QStringLiteral("caché de etiquetas guardada (%1)").arg(cache.size()));
    }
    auto *w3 = new Ventana;
    ok(w3->canciones.size() == 6, QStringLiteral("la segunda vez la biblioteca aparece enseguida (de la caché)"));
    w3->player->stop();

    // Interfaz en .ui (Qt Designer): si falta un widget, el error dice cuál y en qué archivo; y ningún
    // botón toma el foco (si no, Espacio apretaría el último botón tocado en vez de pausar)
    try {
        interfaz::hijo(w3->ui, QStringLiteral("noExiste"));
        ok(false, QStringLiteral("un widget que falta en el .ui da error"));
    } catch (const ErrorInterfaz &e) {
        ok(e.mensaje().contains(QStringLiteral("noExiste")) && e.mensaje().contains(QStringLiteral("ventana.ui")),
           QStringLiteral("un widget que falta en el .ui da un error claro (%1)").arg(e.mensaje()));
    }
    {
        QStringList conFoco;
        for (QPushButton *b : w3->ui->findChildren<QPushButton *>())
            if (b->focusPolicy() != Qt::NoFocus)
                conFoco.append(b->objectName());
        ok(conFoco.isEmpty(), QStringLiteral("ningún botón de ventana.ui toma el foco (%1)").arg(lista(conFoco)));
    }

    // Como Elisa: paneles con divisores; los tamaños se guardan y vuelven, y la cola tiene su resumen
    w3->show();
    (void)QTest::qWaitForWindowExposed(w3);
    w3->mostrarLista(true);
    QTest::qWait(50);
    w3->panel->setSizes({130, 400, 260});
    QTest::qWait(50);
    const QList<int> tam = w3->panel->sizes();
    w3->guardarAjustes();
    {
        Ventana w4;
        w4.resize(w3->size());
        w4.show();
        (void)QTest::qWaitForWindowExposed(&w4);
        QTest::qWait(50);
        ok(w4.panel->sizes() == tam, QStringLiteral("recuerda el tamaño de los paneles (%1 = %2)").arg(numeros(w4.panel->sizes()), numeros(tam)));
        w4.player->stop();
    }
    w3->cargarRutas({M + QStringLiteral("/1 uno.mp3"), M + QStringLiteral("/2 dos.m4a")}, false);
    QTest::qWait(100);
    ok(w3->resumenCola->text().startsWith(QStringLiteral("2 canciones")), QStringLiteral("resumen de la cola (%1)").arg(w3->resumenCola->text()));
    w3->secciones->setCurrentRow(2);
    QTest::qWait(50);
    ok(w3->vistas->currentIndex() == 2 && w3->tituloSeccion->text() == QStringLiteral("АРТИСТЫ"),
       QStringLiteral("elegir una sección cambia la vista y el título"));
    w3->secciones->setCurrentRow(0);
    // Cerrar con los paneles ocultos no les guarda tamaño 0: al volver a abrir y mostrarlos, vuelven como estaban
    const int altoDivisor = w3->divisorPrincipal->sizes()[1];
    w3->mostrarLista(false);
    w3->guardarAjustes();
    w3->mostrarLista(true);
    {
        Ventana w5;
        w5.resize(w3->size());
        w5.show();
        (void)QTest::qWaitForWindowExposed(&w5);
        w5.mostrarLista(true);
        QTest::qWait(50);
        ok(w5.divisorPrincipal->sizes()[1] >= altoDivisor - 2,
           QStringLiteral("cerrar con los paneles ocultos no los achica (%1 ≥ %2)").arg(w5.divisorPrincipal->sizes()[1]).arg(altoDivisor));
        w5.player->stop();
    }

    // Introducción de Doll: pendiente la primera vez, tapa los atajos, se puede ir y volver, y se recuerda
    ok(w3->introPendiente(), QStringLiteral("la introducción está pendiente la primera vez"));
    Ventana::ajustes().setValue(QStringLiteral("intro_vista"), true);   // así quedaba en la 1.5.0
    ok(w3->introPendiente(), QStringLiteral("quien la vio en la 1.5.0 la vuelve a ver una vez (cambió la ventana)"));
    w3->show();
    (void)QTest::qWaitForWindowExposed(w3);
    w3->mostrarLista(true);
    w3->mostrarIntro();
    QTest::qWait(50);
    IntroDoll *intro = w3->intro;
    ok(intro && intro->pasos.size() == PASOS_INTRO.size(),
       QStringLiteral("la introducción tiene todos los pasos (%1)").arg(intro ? intro->pasos.size() : 0));
    const int volumenAntes = w3->volumen->value();
    QTest::keyClick(intro, Qt::Key_Space);
    QTest::keyClick(intro, Qt::Key_Up);
    QTest::qWait(50);
    ok(w3->player->playbackState() != Est::PlayingState && w3->volumen->value() == volumenAntes,
       QStringLiteral("con la introducción abierta, Espacio y ↑ no tocan el reproductor"));
    QTest::keyClick(intro, Qt::Key_Return);
    QTest::qWait(30);
    QTest::keyClick(intro, Qt::Key_Space);   // termina de escribir el paso 2
    QTest::qWait(30);
    {
        const auto zona = intro->zona();
        const QRect abrir(w3->botonAbrir->mapTo(w3, QPoint(0, 0)), w3->botonAbrir->size());
        ok(intro->paso == 1 && zona && zona->contains(abrir) && intro->texto->text() == PASOS_INTRO[1].texto,
           QStringLiteral("el paso 2 ilumina [+] ТРЕКИ con su texto entero"));
        ok(zona && !intro->tarjeta->geometry().intersects(*zona), QStringLiteral("la tarjeta no tapa lo que explica"));
    }
    QTest::keyClick(intro, Qt::Key_Left);
    QTest::qWait(30);
    ok(intro->paso == 0, QStringLiteral("← vuelve al paso anterior"));
    QTest::keyClick(intro, Qt::Key_Escape);
    QTest::qWait(50);
    ok(!w3->intro && !w3->introPendiente(), QStringLiteral("Esc la cierra y no vuelve a salir sola"));
    w3->mostrarLista(false);
    w3->mostrarIntro();
    QTest::qWait(30);
    ok(w3->intro && w3->intro->pasos.size() == PASOS_INTRO.size() - 2,
       QStringLiteral("con el panel cerrado se saltan los pasos de la biblioteca y la cola"));
    if (w3->intro)
        w3->intro->terminar();
    w3->hide();

    // Borrar del disco (nuevo en la 2.0.0): pregunta antes, saca de la cola, la manda a la papelera y la
    // saca de la biblioteca. Con «no», no toca nada.
    {
        const QString papelera = D + QStringLiteral("/datos/Trash");
        QDir().mkpath(papelera);
        const QString B = D + QStringLiteral("/borrar");
        QDir().mkpath(B);
        for (const QString &n : {QStringLiteral("1 uno.mp3"), QStringLiteral("2 dos.mp3"), QStringLiteral("3 tres.mp3")})
            QFile::copy(M + QStringLiteral("/1 uno.mp3"), B + QLatin1Char('/') + n);
        w.cargarRutas({B});
        QTest::qWait(800);
        w.canciones.append(Cancion::crear(B + QStringLiteral("/3 tres.mp3")));
        w.porRuta.insert(bib::norm(B + QStringLiteral("/3 tres.mp3")), w.canciones.last());
        QStringList preguntadas;
        QStringList fallas;
        w.avisarFallasBorrado = [&](const QStringList &f) { fallas = f; };
        w.confirmarBorrado = [&](const QStringList &r) {
            preguntadas = r;
            return false;
        };
        w.borrarDelDisco({w.lista[0], w.lista[2]});
        ok(preguntadas.size() == 2 && w.lista.size() == 3 && QFileInfo::exists(B + QStringLiteral("/1 uno.mp3")),
           QStringLiteral("borrar: con «no» no se toca nada (%1)").arg(lista(bases(w.lista))));
        w.confirmarBorrado = [](const QStringList &) { return true; };
        const qsizetype antes = w.canciones.size();
        w.borrarDelDisco({w.lista[0], w.lista[2]});   // el que suena y el 3.º
        QTest::qWait(300);
        ok(bases(w.lista) == QStringList{QStringLiteral("2 dos.mp3")} && nombre() == QLatin1String("2 dos.mp3"),
           QStringLiteral("borrar: salen de la cola y suena la que queda (%1, %2)").arg(lista(bases(w.lista)), nombre()));
        ok(!QFileInfo::exists(B + QStringLiteral("/1 uno.mp3")) && !QFileInfo::exists(B + QStringLiteral("/3 tres.mp3")) &&
               QFileInfo::exists(B + QStringLiteral("/2 dos.mp3")),
           QStringLiteral("borrar: los archivos ya no están y el otro sí"));
        ok(QDir(papelera + QStringLiteral("/files")).entryList(QDir::Files).size() == 2,
           QStringLiteral("borrar: están en la papelera (%1)").arg(lista(QDir(papelera + QStringLiteral("/files")).entryList(QDir::Files))));
        ok(w.canciones.size() == antes - 1 && !w.porRuta.contains(bib::norm(B + QStringLiteral("/3 tres.mp3"))),
           QStringLiteral("borrar: sale también de la biblioteca"));
        ok(fallas.isEmpty(), QStringLiteral("borrar: sin avisos de error (%1)").arg(lista(fallas)));
        w.borrarDelDisco({B + QStringLiteral("/no-existe.mp3")});
        ok(fallas.size() == 1, QStringLiteral("borrar: lo que no se pudo borrar se avisa (%1)").arg(lista(bases(fallas))));
        w.player->stop();
    }

    // captura con la lista abierta y sonando (en silencio)
    if (!captura.isEmpty()) {
        w2->volumen->setValue(0);
        w2->player->play();
        QTest::qWait(1500);
        w2->grab().save(captura);
    }
    w2->player->stop();
    w.player->stop();
    delete w3;
    delete w2;
    const qsizetype bien = std::count_if(resultados.begin(), resultados.end(), [](const QString &x) { return x.startsWith(QStringLiteral("OK")); });
    std::printf("%s\n\n%lld/%lld bien\n", qPrintable(resultados.join(QLatin1Char('\n'))), (long long)bien, (long long)resultados.size());
    return bien == resultados.size() ? 0 : 1;
}
