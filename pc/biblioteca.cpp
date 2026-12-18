#include "biblioteca.h"

#include "etiquetas.h"

#include <QDir>
#include <QFile>
#include <QFileInfo>
#include <QHash>
#include <QJsonArray>
#include <QJsonDocument>
#include <QRegularExpression>
#include <QSaveFile>

#include <algorithm>

#ifdef Q_OS_WIN
#include <windows.h>
#endif

namespace bib {

const QStringList EXTENSIONES = {
    QStringLiteral("mp3"), QStringLiteral("wav"), QStringLiteral("flac"), QStringLiteral("ogg"),
    QStringLiteral("oga"), QStringLiteral("opus"), QStringLiteral("m4a"), QStringLiteral("aac"),
    QStringLiteral("wma"),
};
const QString SIN_ARTISTA = QStringLiteral("(sin artista)");
const QString SIN_ALBUM = QStringLiteral("(sin álbum)");

namespace {

// Carpetas donde nunca hay música del usuario (en minúsculas)
const QSet<QString> SALTEAR = {
    QStringLiteral("appdata"), QStringLiteral("$recycle.bin"), QStringLiteral("system volume information"),
    QStringLiteral("windows"), QStringLiteral("program files"), QStringLiteral("program files (x86)"),
    QStringLiteral("programdata"), QStringLiteral("recovery"), QStringLiteral("perflogs"),
    QStringLiteral("$windows.~bt"), QStringLiteral("$windows.~ws"), QStringLiteral("node_modules"),
    QStringLiteral("__pycache__"), QStringLiteral("site-packages"), QStringLiteral("proc"),
    QStringLiteral("sys"), QStringLiteral("dev"), QStringLiteral("snap"),
};
const QSet<QString> OCULTAS_AL_EMPEZAR = {
    QStringLiteral("whatsapp voice notes"), QStringLiteral("whatsapp business voice notes"),
};

// Una parte del orden natural: los números van antes que el texto, y se comparan por su valor
struct Parte {
    bool esNumero;
    QString valor;   // número sin ceros adelante, o texto en minúsculas
};

QList<Parte> partesNaturales(const QString &texto)
{
    static const QRegularExpression digitos(QStringLiteral("(\\d+)"));
    QList<Parte> partes;
    qsizetype desde = 0;
    auto it = digitos.globalMatch(texto);
    while (it.hasNext()) {
        const auto m = it.next();
        partes.append({false, texto.mid(desde, m.capturedStart() - desde).toLower()});
        QString n = m.captured(1);
        while (n.size() > 1 && n.startsWith(QLatin1Char('0')))
            n.remove(0, 1);
        partes.append({true, n});
        desde = m.capturedEnd();
    }
    partes.append({false, texto.mid(desde).toLower()});
    return partes;
}

int compararPartes(const QList<Parte> &a, const QList<Parte> &b)
{
    const qsizetype n = qMin(a.size(), b.size());
    for (qsizetype i = 0; i < n; ++i) {
        const Parte &x = a[i];
        const Parte &y = b[i];
        if (x.esNumero != y.esNumero)
            return x.esNumero ? -1 : 1;
        if (x.esNumero && x.valor.size() != y.valor.size())
            return x.valor.size() < y.valor.size() ? -1 : 1;
        const int c = QString::compare(x.valor, y.valor, Qt::CaseSensitive);
        if (c != 0)
            return c < 0 ? -1 : 1;
    }
    if (a.size() != b.size())
        return a.size() < b.size() ? -1 : 1;
    return 0;
}

QString textoJson(const QJsonValue &v)
{
    return v.isString() ? v.toString() : QString();
}

QJsonValue jsonTexto(const QString &s)
{
    return s.isEmpty() ? QJsonValue(QJsonValue::Null) : QJsonValue(s);
}

bool dentroDe(const QString &c, const QString &o)
{
    // c y o ya normalizadas: igual, o adentro («/a/b» está dentro de «/a», «/ab» no)
    if (c == o)
        return true;
    QString base = o;
    while (base.endsWith(QLatin1Char('/')))
        base.chop(1);
    return c.startsWith(base + QLatin1Char('/'));
}

int porPista(const Cancion &a, const Cancion &b)
{
    const qint64 pa = a.pista > 0 ? a.pista : 1000000000;
    const qint64 pb = b.pista > 0 ? b.pista : 1000000000;
    if (pa != pb)
        return pa < pb ? -1 : 1;
    return compararNatural(a.nombre, b.nombre);
}

}  // namespace

// ------------------------------------------------------------------------------- rutas

bool esAudio(const QString &nombre)
{
    const qsizetype punto = nombre.lastIndexOf(QLatin1Char('.'));
    return punto >= 0 && EXTENSIONES.contains(nombre.mid(punto + 1).toLower());
}

int compararNatural(const QString &a, const QString &b)
{
    return compararPartes(partesNaturales(a), partesNaturales(b));
}

QString limpia(const QString &ruta)
{
    return ruta.isEmpty() ? QString() : QDir::cleanPath(QDir::fromNativeSeparators(ruta));
}

QString norm(const QString &ruta)
{
#ifdef Q_OS_WIN
    return limpia(ruta).toLower();
#else
    return limpia(ruta);
#endif
}

QString carpetaDe(const QString &ruta)
{
    const QString r = limpia(ruta);
    const qsizetype barra = r.lastIndexOf(QLatin1Char('/'));
    if (barra < 0)
        return QString();
    if (barra == 0)
        return QStringLiteral("/");
    if (barra == 2 && r.at(1) == QLatin1Char(':'))   // «C:/x» → «C:/»
        return r.left(3);
    return r.left(barra);
}

QString nombreDe(const QString &ruta)
{
    const QString r = limpia(ruta);
    return r.mid(r.lastIndexOf(QLatin1Char('/')) + 1);
}

}  // namespace bib

// ---------------------------------------------------------------------------- canción

Cancion Cancion::crear(const QString &ruta, const QString &titulo, const QString &artista, const QString &album,
                       int pista, qint64 duracion)
{
    Cancion c;
    c.ruta = bib::limpia(ruta);
    c.titulo = titulo;
    c.artista = artista;
    c.album = album;
    c.pista = pista;
    c.duracion = duracion;
    c.carpeta = bib::carpetaDe(c.ruta);
    c.nombre = bib::nombreDe(c.ruta);
    return c;
}

QString Cancion::tituloVisible() const
{
    if (!titulo.isEmpty())
        return titulo;
    const qsizetype punto = nombre.lastIndexOf(QLatin1Char('.'));
    return punto > 0 ? nombre.left(punto) : nombre;
}

namespace bib {

// ---------------------------------------------------------------------------- dónde buscar

QStringList raicesPorDefecto()
{
    QStringList raices{QDir::homePath()};
#ifdef Q_OS_WIN
    const DWORD mascara = GetLogicalDrives();
    QString sistema = qEnvironmentVariable("SystemDrive", QStringLiteral("C:")).toUpper();
    while (sistema.endsWith(QLatin1Char('\\')))
        sistema.chop(1);
    for (int i = 0; i < 26; ++i) {
        if (!(mascara & (1u << i)))
            continue;
        const QString letra = QString(QChar('A' + i)) + QLatin1Char(':');
        const QString raiz = letra + QLatin1Char('\\');
        // 3 = disco fijo, 2 = extraíble (pendrive). Del disco del sistema alcanza con la carpeta del usuario.
        const UINT tipo = GetDriveTypeW(reinterpret_cast<const wchar_t *>(raiz.utf16()));
        if ((tipo == DRIVE_REMOVABLE || tipo == DRIVE_FIXED) && letra != sistema)
            raices.append(letra + QLatin1Char('/'));
    }
#elif defined(Q_OS_MACOS)
    for (const QString &n : QDir(QStringLiteral("/Volumes")).entryList(QDir::Dirs | QDir::NoDotAndDotDot))
        raices.append(QStringLiteral("/Volumes/") + n);
#else
    const QString usuario = qEnvironmentVariable("USER");
    for (const QString &base : {QStringLiteral("/run/media/") + usuario, QStringLiteral("/media/") + usuario,
                                QStringLiteral("/mnt")}) {
        QDir d(base);
        if (!d.exists())
            continue;
        QStringList nombres = d.entryList(QDir::Dirs | QDir::NoDotAndDotDot | QDir::Hidden);
        std::sort(nombres.begin(), nombres.end());
        for (const QString &n : nombres)
            raices.append(base + QLatin1Char('/') + n);
    }
#endif
    QSet<QString> vistas;
    QStringList resultado;
    for (const QString &r : raices) {
        const QString absoluta = limpia(QFileInfo(r).absoluteFilePath());
        if (QFileInfo(r).isDir() && !vistas.contains(norm(absoluta))) {
            vistas.insert(norm(absoluta));
            resultado.append(absoluta);
        }
    }
    return resultado;
}

QStringList buscarArchivos(const QStringList &raices, const std::function<bool()> &cancelar,
                           const std::function<void(int)> &progreso)
{
    QStringList encontrados;
    QSet<QString> vistos;
    for (const QString &raiz : raices) {
        QStringList pila{limpia(raiz)};
        while (!pila.isEmpty()) {
            if (cancelar && cancelar())
                return encontrados;
            const QString carpeta = pila.takeLast();
            QDir dir(carpeta);
            if (!dir.exists())
                continue;
            const QFileInfoList entradas =
                dir.entryInfoList(QDir::AllEntries | QDir::NoDotAndDotDot | QDir::Hidden | QDir::System, QDir::NoSort);
            bool nomedia = false;
            for (const QFileInfo &e : entradas)
                if (e.fileName() == QLatin1String(".nomedia")) {
                    nomedia = true;
                    break;
                }
            if (nomedia)
                continue;
            for (const QFileInfo &e : entradas) {
                const QString nombre = e.fileName();
                if (e.isDir()) {
                    if (e.isSymLink() || e.isJunction())
                        continue;   // como os.scandir sin seguir enlaces
                    if (!nombre.startsWith(QLatin1Char('.')) && !SALTEAR.contains(nombre.toLower()))
                        pila.append(limpia(e.filePath()));
                } else if (e.isFile() && esAudio(nombre)) {
                    const QString ruta = limpia(e.filePath());
                    const QString clave = norm(ruta);
                    if (!vistos.contains(clave)) {
                        vistos.insert(clave);
                        encontrados.append(ruta);
                    }
                }
            }
            if (progreso && encontrados.size() % 200 == 0)
                progreso(int(encontrados.size()));
        }
    }
    return encontrados;
}

// ---------------------------------------------------------------------------- etiquetas

Cancion leerCancion(const QString &ruta)
{
    const Etiquetas e = leerEtiquetas(ruta);
    return Cancion::crear(ruta, e.titulo, e.artista, e.album, e.pista, e.duracion);
}

QJsonObject cargarCache(const QString &archivo)
{
    QFile f(archivo);
    if (!f.open(QIODevice::ReadOnly))
        return {};
    const QJsonDocument doc = QJsonDocument::fromJson(f.readAll());
    return doc.isObject() ? doc.object() : QJsonObject();
}

bool guardarCache(const QString &archivo, const QJsonObject &cache)
{
    QDir().mkpath(QFileInfo(archivo).absolutePath());
    QSaveFile f(archivo);
    if (!f.open(QIODevice::WriteOnly))
        return false;
    f.write(QJsonDocument(cache).toJson(QJsonDocument::Compact));
    return f.commit();
}

static Cancion desdeGuardado(const QString &ruta, const QJsonArray &d)
{
    return Cancion::crear(ruta, textoJson(d[2]), textoJson(d[3]), textoJson(d[4]), d[5].toInt(),
                          qint64(d[6].toDouble()));
}

QList<Cancion> indexar(const QStringList &rutas, const QJsonObject &cache, QJsonObject *nueva,
                       const std::function<bool()> &cancelar, const std::function<void(int, int)> &progreso)
{
    QList<Cancion> canciones;
    QJsonObject resultado;
    for (qsizetype i = 0; i < rutas.size(); ++i) {
        if (cancelar && cancelar())
            break;
        const QString &ruta = rutas[i];
        const QFileInfo info(ruta);
        if (!info.exists())
            continue;
        const qint64 mtime = info.lastModified().toSecsSinceEpoch();
        const qint64 tamano = info.size();
        const QJsonValue guardado = cache.value(ruta);
        Cancion c;
        const QJsonArray d = guardado.toArray();
        if (guardado.isArray() && d.size() == 7 && qint64(d[0].toDouble()) == mtime && qint64(d[1].toDouble()) == tamano)
            c = desdeGuardado(ruta, d);
        else
            c = leerCancion(ruta);
        resultado.insert(ruta, QJsonArray{mtime, tamano, jsonTexto(c.titulo), jsonTexto(c.artista),
                                          jsonTexto(c.album), c.pista, c.duracion});
        canciones.append(c);
        if (progreso && i % 100 == 0)
            progreso(int(i), int(rutas.size()));
    }
    if (nueva)
        *nueva = resultado;
    return canciones;
}

QList<Cancion> desdeCache(const QJsonObject &cache)
{
    QList<Cancion> canciones;
    for (auto it = cache.begin(); it != cache.end(); ++it) {
        const QJsonArray d = it.value().toArray();
        if (it.value().isArray() && d.size() == 7)
            canciones.append(desdeGuardado(it.key(), d));
    }
    return canciones;
}

// ---------------------------------------------------------------------------- lista negra

bool oculta(const QString &carpeta, const QSet<QString> &negra)
{
    const QString c = norm(carpeta);
    for (const QString &n : negra)
        if (dentroDe(c, norm(n)))
            return true;
    return false;
}

QList<Cancion> visibles(const QList<Cancion> &canciones, const QSet<QString> &negra)
{
    if (negra.isEmpty())
        return canciones;
    QList<Cancion> resultado;
    QHash<QString, bool> yaVistas;   // muchas canciones comparten carpeta
    for (const Cancion &c : canciones) {
        auto it = yaVistas.find(c.carpeta);
        if (it == yaVistas.end())
            it = yaVistas.insert(c.carpeta, oculta(c.carpeta, negra));
        if (!it.value())
            resultado.append(c);
    }
    return resultado;
}

QString raizDe(const QString &carpeta, const QStringList &raices)
{
    const QString c = norm(carpeta);
    QString mejor;
    for (const QString &r : raices)
        if (dentroDe(c, norm(r)) && r.size() > mejor.size())
            mejor = r;
    return mejor;
}

QString rutaVisible(const QString &carpeta, const QStringList &raices)
{
    Q_UNUSED(raices)
    const QString casa = limpia(QDir::homePath());
    if (!raizDe(carpeta, {casa}).isEmpty()) {
        const QString relativa = QDir(casa).relativeFilePath(limpia(carpeta));
        return relativa.isEmpty() || relativa == QLatin1String(".") ? QStringLiteral("~")
                                                                     : QDir::toNativeSeparators(relativa);
    }
    return QDir::toNativeSeparators(limpia(carpeta));
}

QStringList ancestros(const QString &carpeta, const QStringList &raices, int maximo)
{
    const QString raiz = raizDe(carpeta, raices);
    QStringList lista;
    QString c = limpia(carpeta);
    while (lista.size() < maximo) {
        if (!raiz.isEmpty() && norm(c) == norm(raiz))
            break;
        const QString padre = carpetaDe(c);
        if (padre.isEmpty() || padre == c)   // raíz del disco
            break;
        lista.append(c);
        c = padre;
    }
    return lista;
}

QSet<QString> ocultasAlEmpezar(const QList<Cancion> &canciones)
{
    QSet<QString> resultado;
    QSet<QString> carpetas;
    for (const Cancion &c : canciones)
        carpetas.insert(c.carpeta);
    for (const QString &carpeta : carpetas) {
        const QStringList partes = carpeta.split(QLatin1Char('/'));
        for (qsizetype i = 1; i < partes.size(); ++i)
            if (OCULTAS_AL_EMPEZAR.contains(partes[i].toLower())) {
                resultado.insert(partes.mid(0, i + 1).join(QLatin1Char('/')));
                break;
            }
    }
    return resultado;
}

// ---------------------------------------------------------------------------- buscar

QString normalizar(const QString &texto)
{
    const QString descompuesto = texto.toLower().normalized(QString::NormalizationForm_D);
    QString resultado;
    resultado.reserve(descompuesto.size());
    for (const QChar ch : descompuesto)
        if (ch.category() != QChar::Mark_NonSpacing)
            resultado.append(ch);
    return resultado;
}

static QStringList palabras(const QString &busqueda)
{
    return normalizar(busqueda).split(QRegularExpression(QStringLiteral("\\s+")), Qt::SkipEmptyParts);
}

static bool coincide(const QString &texto, const QStringList &ps)
{
    for (const QString &p : ps)
        if (!texto.contains(p))
            return false;
    return true;
}

QList<Cancion> buscar(const QList<Cancion> &canciones, const QString &busqueda)
{
    const QStringList ps = palabras(busqueda);
    if (ps.isEmpty())
        return canciones;
    QList<Cancion> resultado;
    for (const Cancion &c : canciones) {
        QStringList partes;
        for (const QString &x : {c.titulo, c.artista, c.album, c.nombre, nombreDe(c.carpeta)})
            if (!x.isEmpty())
                partes.append(x);
        if (coincide(normalizar(partes.join(QLatin1Char(' '))), ps))
            resultado.append(c);
    }
    return resultado;
}

QList<Grupo> buscarGrupos(const QList<Grupo> &grupos, const QString &busqueda)
{
    const QStringList ps = palabras(busqueda);
    if (ps.isEmpty())
        return grupos;
    QList<Grupo> resultado;
    for (const Grupo &g : grupos)
        if (coincide(normalizar(g.nombre + QLatin1Char(' ') + g.detalle), ps) || !buscar(g.canciones, busqueda).isEmpty())
            resultado.append(g);
    return resultado;
}

// ---------------------------------------------------------------------------- ordenar y agrupar

QList<Cancion> cancionesOrdenadas(QList<Cancion> canciones)
{
    std::stable_sort(canciones.begin(), canciones.end(), [](const Cancion &a, const Cancion &b) {
        const int c = compararNatural(a.tituloVisible(), b.tituloVisible());
        return c != 0 ? c < 0 : compararNatural(a.nombre, b.nombre) < 0;
    });
    return canciones;
}

// Agrupa respetando el orden en que aparece cada clave (como un dict de Python)
template <typename Clave>
static QList<QPair<QString, QList<Cancion>>> agrupar(const QList<Cancion> &canciones, Clave clave)
{
    QList<QPair<QString, QList<Cancion>>> grupos;
    QHash<QString, qsizetype> posicion;
    for (const Cancion &c : canciones) {
        const QString k = clave(c);
        auto it = posicion.find(k);
        if (it == posicion.end()) {
            it = posicion.insert(k, grupos.size());
            grupos.append({k, {}});
        }
        grupos[it.value()].second.append(c);
    }
    return grupos;
}

static void ordenarPorNombre(QList<Grupo> &grupos)
{
    std::stable_sort(grupos.begin(), grupos.end(),
                     [](const Grupo &a, const Grupo &b) { return compararNatural(a.nombre, b.nombre) < 0; });
}

QList<Grupo> albumes(const QList<Cancion> &canciones)
{
    // Sin etiqueta de álbum, cada carpeta es un álbum aparte
    const auto grupos = agrupar(canciones, [](const Cancion &c) {
        return c.album.isEmpty() ? QStringLiteral("c:") + c.carpeta : QStringLiteral("a:") + c.album;
    });
    QList<Grupo> resultado;
    for (const auto &[clave, cs] : grupos) {
        QStringList artistas;
        for (const Cancion &c : cs)
            if (!c.artista.isEmpty() && !artistas.contains(c.artista))
                artistas.append(c.artista);
        std::sort(artistas.begin(), artistas.end());
        const QString detalle = artistas.isEmpty() ? SIN_ARTISTA : artistas.size() == 1 ? artistas[0] : QStringLiteral("varios");
        QString nombre = !cs[0].album.isEmpty() ? cs[0].album : nombreDe(cs[0].carpeta);
        if (nombre.isEmpty())
            nombre = SIN_ALBUM;
        QList<Cancion> ordenadas = cs;
        std::stable_sort(ordenadas.begin(), ordenadas.end(),
                         [](const Cancion &a, const Cancion &b) { return porPista(a, b) < 0; });
        resultado.append({QStringLiteral("album:") + clave, nombre, detalle, ordenadas});
    }
    ordenarPorNombre(resultado);
    return resultado;
}

QList<Grupo> artistas(const QList<Cancion> &canciones)
{
    const auto grupos = agrupar(canciones, [](const Cancion &c) { return c.artista.isEmpty() ? SIN_ARTISTA : c.artista; });
    QList<Grupo> resultado;
    for (const auto &[artista, cs] : grupos) {
        QSet<QString> albumesDistintos;
        for (const Cancion &c : cs)
            if (!c.album.isEmpty())
                albumesDistintos.insert(c.album);
        const qsizetype n = albumesDistintos.size();
        QList<Cancion> ordenadas = cs;
        std::stable_sort(ordenadas.begin(), ordenadas.end(), [](const Cancion &a, const Cancion &b) {
            const QString aa = a.album.isEmpty() ? QString(QChar(0xFFFF)) : a.album;
            const QString ab = b.album.isEmpty() ? QString(QChar(0xFFFF)) : b.album;
            const int c = compararNatural(aa, ab);
            return c != 0 ? c < 0 : porPista(a, b) < 0;
        });
        const QString detalle = n == 1 ? QStringLiteral("1 álbum") : QStringLiteral("%1 álbumes").arg(n);
        resultado.append({QStringLiteral("artista:") + artista, artista, detalle, ordenadas});
    }
    ordenarPorNombre(resultado);
    return resultado;
}

QList<Grupo> carpetas(const QList<Cancion> &canciones, const QStringList &raices)
{
    const auto grupos = agrupar(canciones, [](const Cancion &c) { return c.carpeta; });
    QList<Grupo> resultado;
    for (const auto &[carpeta, cs] : grupos) {
        const QString visible = rutaVisible(carpeta, raices);
        QString padre = carpetaDe(visible);
        if (padre.isEmpty())
            padre = visible != QLatin1String("~") ? QStringLiteral("~") : QString();
        QString nombre = nombreDe(carpeta);
        if (nombre.isEmpty())
            nombre = QDir::toNativeSeparators(carpeta);
        QList<Cancion> ordenadas = cs;
        std::stable_sort(ordenadas.begin(), ordenadas.end(),
                         [](const Cancion &a, const Cancion &b) { return compararNatural(a.nombre, b.nombre) < 0; });
        resultado.append({QStringLiteral("carpeta:") + carpeta, nombre, QDir::toNativeSeparators(padre), ordenadas});
    }
    // Parte por parte, así cada carpeta queda seguida de sus subcarpetas
    auto partes = [](const Grupo &g) {
        const QString detalle = QDir::fromNativeSeparators(g.detalle);
        return (detalle.isEmpty() ? g.nombre : detalle + QLatin1Char('/') + g.nombre).split(QLatin1Char('/'));
    };
    std::stable_sort(resultado.begin(), resultado.end(), [&](const Grupo &a, const Grupo &b) {
        const QStringList pa = partes(a), pb = partes(b);
        const qsizetype n = qMin(pa.size(), pb.size());
        for (qsizetype i = 0; i < n; ++i) {
            const int c = compararNatural(pa[i], pb[i]);
            if (c != 0)
                return c < 0;
        }
        return pa.size() < pb.size();
    });
    return resultado;
}

}  // namespace bib
