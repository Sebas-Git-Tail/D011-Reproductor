// Biblioteca de D011: busca música en las carpetas del usuario y en los otros discos.
//
// - Recorre la carpeta del usuario y los otros discos (en Windows) o lo montado en /run/media,
//   /media y /mnt (en Linux), sin entrar a carpetas del sistema, ocultas, ni con un «.nomedia».
// - Lee título, artista, álbum, número de pista y duración (con TagLib) y los guarda en una caché
//   (biblioteca.json, el mismo formato que la versión en Python): la segunda vez solo lee los
//   archivos nuevos o cambiados.
// - La lista negra son carpetas (con todas sus subcarpetas) que no se muestran: por ejemplo las
//   notas de voz de WhatsApp, que arrancan ocultas.
//
// Lo mismo hace la versión de Android (android/…/Indice.kt).
// Las rutas van siempre con «/» (como las usa Qt); al mostrarlas se pasan a las del sistema.
#pragma once

#include <QJsonObject>
#include <QList>
#include <QMetaType>
#include <QSet>
#include <QString>
#include <QStringList>

#include <functional>

struct Cancion {
    QString ruta;
    QString titulo;
    QString artista;
    QString album;
    int pista = 0;          // disco*1000 + pista, como Android (0 = sin número)
    qint64 duracion = 0;    // ms
    QString carpeta;
    QString nombre;

    static Cancion crear(const QString &ruta, const QString &titulo = {}, const QString &artista = {},
                         const QString &album = {}, int pista = 0, qint64 duracion = 0);
    QString tituloVisible() const;
};

struct Grupo {
    QString clave;
    QString nombre;
    QString detalle;
    QList<Cancion> canciones;
};

Q_DECLARE_METATYPE(Cancion)

namespace bib {

extern const QStringList EXTENSIONES;
extern const QString SIN_ARTISTA;
extern const QString SIN_ALBUM;

bool esAudio(const QString &nombre);
// <0, 0 o >0, como «2 tema» antes que «10 tema», sin distinguir mayúsculas
int compararNatural(const QString &a, const QString &b);
inline bool menorNatural(const QString &a, const QString &b) { return compararNatural(a, b) < 0; }

// Una ruta en la forma de Qt («/»), sin «..» ni barras de más
QString limpia(const QString &ruta);
// La clave para comparar rutas: limpia y, en Windows, sin distinguir mayúsculas
QString norm(const QString &ruta);
QString carpetaDe(const QString &ruta);
QString nombreDe(const QString &ruta);

// ---------------------------------------------------------------------------- dónde buscar
QStringList raicesPorDefecto();
QStringList buscarArchivos(const QStringList &raices, const std::function<bool()> &cancelar = {},
                           const std::function<void(int)> &progreso = {});

// ---------------------------------------------------------------------------- etiquetas
Cancion leerCancion(const QString &ruta);
QJsonObject cargarCache(const QString &archivo);
bool guardarCache(const QString &archivo, const QJsonObject &cache);
// Canciones de las rutas, usando la caché {ruta: [mtime, tamaño, título, artista, álbum, pista, ms]}.
// Solo lee las etiquetas de lo nuevo o cambiado; en `nueva` deja la caché actualizada.
QList<Cancion> indexar(const QStringList &rutas, const QJsonObject &cache, QJsonObject *nueva,
                       const std::function<bool()> &cancelar = {},
                       const std::function<void(int, int)> &progreso = {});
QList<Cancion> desdeCache(const QJsonObject &cache);

// ---------------------------------------------------------------------------- lista negra
bool oculta(const QString &carpeta, const QSet<QString> &negra);
QList<Cancion> visibles(const QList<Cancion> &canciones, const QSet<QString> &negra);
QString raizDe(const QString &carpeta, const QStringList &raices);
QString rutaVisible(const QString &carpeta, const QStringList &raices);
QStringList ancestros(const QString &carpeta, const QStringList &raices, int maximo = 5);
QSet<QString> ocultasAlEmpezar(const QList<Cancion> &canciones);

// ---------------------------------------------------------------------------- buscar
QString normalizar(const QString &texto);
QList<Cancion> buscar(const QList<Cancion> &canciones, const QString &busqueda);
QList<Grupo> buscarGrupos(const QList<Grupo> &grupos, const QString &busqueda);

// ---------------------------------------------------------------------------- ordenar y agrupar
QList<Cancion> cancionesOrdenadas(QList<Cancion> canciones);
QList<Grupo> albumes(const QList<Cancion> &canciones);
QList<Grupo> artistas(const QList<Cancion> &canciones);
QList<Grupo> carpetas(const QList<Cancion> &canciones, const QStringList &raices);

}  // namespace bib
