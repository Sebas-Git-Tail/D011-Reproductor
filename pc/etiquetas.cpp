#include "etiquetas.h"

#include <QFile>
#include <QRegularExpression>

#include <audioproperties.h>
#include <fileref.h>
#include <tag.h>
#include <tpropertymap.h>
#include <tvariant.h>

namespace {

QString texto(const TagLib::String &s)
{
    return QString::fromUtf8(s.toCString(true)).trimmed();
}

QString primera(const TagLib::PropertyMap &p, const char *clave)
{
    const auto it = p.find(clave);
    if (it == p.end())
        return {};
    for (const auto &valor : it->second) {
        const QString t = texto(valor);
        if (!t.isEmpty())
            return t;
    }
    return {};
}

// «3/12» → 3
int numero(const QString &t)
{
    static const QRegularExpression re(QStringLiteral("^\\s*(\\d+)"));
    const auto m = re.match(t);
    return m.hasMatch() ? m.captured(1).left(6).toInt() : 0;
}

// TagLib quiere la ruta como wchar_t en Windows y en bytes del sistema en Linux
class Archivo {
public:
    explicit Archivo(const QString &ruta)
#ifdef Q_OS_WIN
        : ruta_(ruta), ref_(reinterpret_cast<const wchar_t *>(ruta_.utf16()), true,
                            TagLib::AudioProperties::Average)
#else
        : bytes_(QFile::encodeName(ruta)), ref_(bytes_.constData(), true, TagLib::AudioProperties::Average)
#endif
    {
    }
    TagLib::FileRef &ref() { return ref_; }

private:
#ifdef Q_OS_WIN
    QString ruta_;
#else
    QByteArray bytes_;
#endif
    TagLib::FileRef ref_;
};

}  // namespace

Etiquetas leerEtiquetas(const QString &ruta)
{
    Etiquetas e;
    Archivo archivo(ruta);
    auto &f = archivo.ref();
    if (f.isNull())
        return e;
    if (auto *propiedades = f.audioProperties())
        e.duracion = qMax(0, propiedades->lengthInMilliseconds());
    if (auto *tag = f.tag()) {
        e.titulo = texto(tag->title());
        e.artista = texto(tag->artist());   // en los wma es «Author»
        e.album = texto(tag->album());
    }
    const TagLib::PropertyMap p = f.properties();
    if (e.titulo.isEmpty())
        e.titulo = primera(p, "TITLE");
    if (e.artista.isEmpty())
        e.artista = primera(p, "ARTIST");
    if (e.artista.isEmpty())
        e.artista = primera(p, "ALBUMARTIST");
    if (e.album.isEmpty())
        e.album = primera(p, "ALBUM");
    e.pista = numero(primera(p, "DISCNUMBER")) * 1000 + numero(primera(p, "TRACKNUMBER"));
    return e;
}

QByteArray leerPortada(const QString &ruta)
{
    Archivo archivo(ruta);
    auto &f = archivo.ref();
    if (f.isNull())
        return {};
    const auto imagenes = f.complexProperties("PICTURE");
    QByteArray primera;
    for (const auto &imagen : imagenes) {
        const auto it = imagen.find("data");
        if (it == imagen.end())
            continue;
        const TagLib::ByteVector datos = it->second.toByteVector();
        if (datos.isEmpty())
            continue;
        QByteArray bytes(datos.data(), static_cast<qsizetype>(datos.size()));
        const auto tipo = imagen.find("pictureType");
        if (tipo != imagen.end() && tipo->second.toString() == "Front Cover")
            return bytes;   // la tapa primero
        if (primera.isEmpty())
            primera = bytes;
    }
    return primera;
}
