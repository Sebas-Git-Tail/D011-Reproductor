// La ventana de D011, como la de Elisa (KDE): arriba el reproductor y abajo tres paneles
// (secciones | biblioteca | cola) con divisores que se arrastran. La interfaz está en interfaz/ventana.ui.
#pragma once

#include "biblioteca.h"

#include <QHash>
#include <QMap>
#include <QMediaPlayer>
#include <QPixmap>
#include <QPointer>
#include <QSet>
#include <QSettings>
#include <QStringList>
#include <QTimer>
#include <QWidget>

#include <atomic>
#include <functional>
#include <memory>
#include <optional>

class BarraTiempo;
class IntroDoll;
class QAudioBufferOutput;
class QAudioOutput;
class QLabel;
class QLineEdit;
class QListWidget;
class QMenu;
class QPushButton;
class QSlider;
class QSplitter;
class QStackedWidget;
class QThread;
class QTreeWidget;
class QTreeWidgetItem;
class Visualizador;

extern const char *const VERSION_D011;
extern const QStringList REPETIR;   // «no», «todo», «uno»
constexpr int SALTO_MS = 5000;      // ← / → adelantan o retroceden esto
constexpr int INTRO_REVISION = 2;   // 1: la 1.5.0; 2: con los paneles de la 1.6.0

struct PasoTexto {
    QStringList claves;
    QString texto;
};
extern const QList<PasoTexto> PASOS_INTRO;
extern const QString CREDITOS;

QStringList expandirRutas(const QStringList &rutas);
QString formatoTiempo(qint64 ms);

// Busca la música en un hilo aparte y avisa con señales (llegan en el hilo de la ventana)
class Indexador : public QObject {
    Q_OBJECT
public:
    Indexador(const QStringList &raices, const QString &archivoCache, QObject *padre = nullptr);
    ~Indexador() override;
    void empezar();
    void cancelar() { cancelar_ = true; }
    bool corriendo() const { return corriendo_; }

signals:
    void avance(const QString &texto);
    void listo(const QList<Cancion> &canciones);

private:
    void correr();
    QStringList raices_;
    QString archivoCache_;
    std::atomic<bool> corriendo_{false};
    std::atomic<bool> cancelar_{false};
    QThread *hilo_ = nullptr;
};

class Ventana : public QWidget {
    Q_OBJECT
public:
    Ventana();
    ~Ventana() override;

    // ------------------------------------------------------------- reproducción
    void cargarRutas(const QStringList &rutas, bool reproducir = true, int indice = 0, qint64 posicion = 0);
    void agregarRutas(const QStringList &rutas);
    void reproducirDespues(const QStringList &rutas);
    void tocarFila(int fila);
    void quitarElegidos();
    void vaciarLista();
    void abrir(bool archivos, bool agregar);
    void alternar();
    void reproducir(bool aviso = true);
    void pausar(bool aviso = true);
    void detener(bool aviso = true);
    void siguiente(bool aviso = true);
    void anterior(bool aviso = true);
    void saltar(qint64 ms);
    bool avanzar(int paso, bool automatico = false);
    void rehacerOrden();

    // ------------------------------------------------------------- borrar del disco
    // Manda a la papelera las canciones (pide confirmación antes). Las saca de la cola y de la biblioteca.
    void borrarDelDisco(const QStringList &rutas);
    void borrarElegidasCola();
    // Para las pruebas: qué contestar a «¿borrar?» sin mostrar el cuadro
    std::function<bool(const QStringList &)> confirmarBorrado;
    std::function<void(const QStringList &)> avisarFallasBorrado;

    // ------------------------------------------------------------- lista y biblioteca
    bool listaAbierta() const;
    void mostrarLista(bool visible, bool ajustarTamano = true);
    void refrescarBiblioteca();
    void abrirGrupo(int tipo, const QString &clave);
    void cerrarGrupo(int tipo);
    void grupoAbiertoHacer(int tipo, bool cargar);
    void tocarDeArbol(QTreeWidget *arbol, QTreeWidgetItem *item);
    void buscarMusica();
    void mostrarCarpeta(const QString &carpeta);
    void ocultarCarpeta(const QString &carpeta);
    int seccion() const;
    QString archivoCache() const;

    // ------------------------------------------------------------- introducción y ajustes
    void mostrarIntro();
    bool introPendiente() const;
    void acercaDe();
    static QSettings ajustes();
    void guardarAjustes();
    void restaurarLista();

    // Estado (público para las pruebas)
    QStringList lista;            // rutas, en el orden de la lista
    int indice = 0;               // tema actual (posición en lista)
    QList<int> orden;             // orden de reproducción (mezclado si está en aleatorio)
    int posOrden = 0;
    bool aleatorio = false;
    QString repetir = QStringLiteral("no");
    QHash<QString, QPair<QString, QString>> titulos;   // ruta -> (título, artista) ya leídos
    QString ultimoError;
    QList<Cancion> canciones;     // todas las encontradas (también las de carpetas ocultas)
    QHash<QString, Cancion> porRuta;   // clave bib::norm(ruta)
    QSet<QString> negra;
    QStringList raices;
    Indexador *indexador = nullptr;
    QPointer<IntroDoll> intro;

    QMediaPlayer *player = nullptr;
    QWidget *ui = nullptr;
    QLabel *pantalla = nullptr;
    Visualizador *visualizador = nullptr;
    QLabel *portada = nullptr;
    BarraTiempo *barra = nullptr;
    QSlider *volumen = nullptr;
    QPushButton *botonRepetir = nullptr;
    QPushButton *botonAbrir = nullptr;
    QListWidget *panelLista = nullptr;
    QLabel *resumenCola = nullptr;
    QSplitter *divisorPrincipal = nullptr;
    QSplitter *panel = nullptr;
    QListWidget *secciones = nullptr;
    QStackedWidget *vistas = nullptr;
    QLabel *tituloSeccion = nullptr;
    QLineEdit *buscador = nullptr;
    QTreeWidget *arbolCanciones = nullptr;
    struct VistaGrupo {
        QStackedWidget *pila;
        QListWidget *lista;
        QLabel *titulo;
        QTreeWidget *arbol;
    };
    QMap<int, VistaGrupo> vistasGrupo;   // 2 álbumes, 3 artistas, 4 carpetas

protected:
    void resizeEvent(QResizeEvent *evento) override;
    void dragEnterEvent(QDragEnterEvent *evento) override;
    void dragMoveEvent(QDragMoveEvent *evento) override;
    void dropEvent(QDropEvent *evento) override;
    void paintEvent(QPaintEvent *evento) override;
    void closeEvent(QCloseEvent *evento) override;
    void showEvent(QShowEvent *evento) override;
#ifdef Q_OS_WIN
    bool nativeEvent(const QByteArray &tipo, void *mensaje, qintptr *resultado) override;
#endif

public:
    void soltar(const QList<QUrl> &urls, const QPoint &punto, Qt::KeyboardModifiers modificadores);

private:
    void armarInterfaz();
    void armarAtajos();
    void armarBiblioteca();
    QTreeWidget *prepararArbol(QTreeWidget *arbol);
    void ponerPortada(const QByteArray &datos);
    void mostrarModos();
    QString textoTema(const QString &ruta) const;
    void actualizarVisor();
    void entrarEnPantalla();
    void refrescarLista();
    void marcarActual();
    void listaReordenada();
    void menuLista(const QPoint &punto);
    void menuCola();
    void accionesCola(QMenu *menu);
    void irALaActual();
    void resumirCola();
    void menuAbrir();
    void tocarActual(bool reproducir = true);
    void cambiarAleatorio();
    void cambiarRepetir();
    void cambiarVolumen(int valor);
    void cambioPosicion(qint64 posicion);
    void cambioDuracion(qint64 duracion);
    void cambioEstadoReproduccion(QMediaPlayer::PlaybackState estado);
    void cambioMetadatos();
    void cambioEstadoMedia(QMediaPlayer::MediaStatus estado);
    void errorReproduccion(QMediaPlayer::Error error, const QString &mensaje);
    void vigilar();
    void saltarPorError(int indiceAntes);
    void cambioSeccion(int fila);
    QStringList raicesActuales() const;
    void avanceBiblioteca(const QString &texto);
    void bibliotecaLista(const QList<Cancion> &nuevas);
    void ponerCanciones(const QList<Cancion> &nuevas);
    void mostrarEstadoBiblioteca(const QString &extra = {});
    void guardarNegra();
    void llenarArbol(QTreeWidget *arbol, const QList<Cancion> &lista);
    void resaltar(QTreeWidgetItem *item, bool actual);
    void marcarActualBiblioteca();
    void irAlBuscador();
    void escape();
    void menuCanciones(QTreeWidget *arbol, const QPoint &punto);
    void menuGrupo(int tipo, QListWidget *listaGrupos, const QPoint &punto);
    void menuGeneral();
    void menuBiblioteca();
    void agregarCarpetaBiblioteca();
    void sacarCarpetaBiblioteca(const QString &carpeta);
    void verOcultas();
    void introTerminada();
    QMap<QString, QList<QWidget *>> partesIntro() const;
    void cargarAjustes();
    void registrarTeclasGlobales();
    void soltarTeclasGlobales();

    QAudioOutput *audio_ = nullptr;
    QAudioBufferOutput *salidaBuffers_ = nullptr;
    int erroresSeguidos_ = 0;
    qint64 posicionPendiente_ = 0;
    QString colorPantalla_;
    qint64 ultimaPosicion_ = -1;
    int segundosQuieto_ = 0;
    QTimer vigia_;
    QPixmap portadaDefecto_;
    QPixmap fondo_;
    QPixmap fondoEscalado_;
    int tamPortada_ = 100;
    bool volverABuscar_ = false;
    QMap<int, QString> abiertos_;                 // sección → clave del álbum/artista/carpeta abierto
    QMap<int, QHash<QString, Grupo>> grupos_;     // sección → {clave: grupo}
    QTimer relojBusqueda_;
    std::optional<QPair<int, QByteArray>> antesDeOcultar_;   // alto de la ventana y divisor de arriba
    QHash<int, std::function<void()>> teclasGlobales_;

    QPushButton *botonMenu_ = nullptr;
    QPushButton *botonAnterior_ = nullptr;
    QPushButton *botonReproducir_ = nullptr;
    QPushButton *botonPausa_ = nullptr;
    QPushButton *botonStop_ = nullptr;
    QPushButton *botonSiguiente_ = nullptr;
    QPushButton *botonLista_ = nullptr;
    QPushButton *botonAleatorio_ = nullptr;
    QLabel *etiquetaVolumen_ = nullptr;
    QLabel *valorVolumen_ = nullptr;
    QWidget *panelSecciones_ = nullptr;
    QWidget *panelBiblioteca_ = nullptr;
    QWidget *panelCola_ = nullptr;
    QPushButton *botonMenuBiblioteca_ = nullptr;
    QLabel *estadoBiblioteca_ = nullptr;
};
