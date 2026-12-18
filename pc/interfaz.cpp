#include "interfaz.h"

#include "controles.h"

#include <QCoreApplication>
#include <QDialog>
#include <QDir>
#include <QFile>
#include <QFileInfo>
#include <QStandardPaths>
#include <QUiLoader>
#include <QVBoxLayout>

namespace interfaz {

namespace {

// QUiLoader no conoce los widgets propios que aparecen «promovidos» en los .ui
class Cargador : public QUiLoader {
public:
    using QUiLoader::QUiLoader;
    QWidget *createWidget(const QString &clase, QWidget *padre, const QString &nombre) override
    {
        QWidget *w = nullptr;
        if (clase == QLatin1String("BarraTiempo"))
            w = new BarraTiempo(padre);
        else if (clase == QLatin1String("Visualizador"))
            w = new Visualizador(padre);
        else
            return QUiLoader::createWidget(clase, padre, nombre);
        w->setObjectName(nombre);
        return w;
    }
};

const QStringList EXTENSIONES_IMAGEN = {QStringLiteral(".png"), QStringLiteral(".jpg"), QStringLiteral(".jpeg"),
                                         QStringLiteral(".webp")};

}  // namespace

QString carpeta()
{
    QStringList candidatas;
    const QString variable = qEnvironmentVariable("D011_INTERFAZ");
    if (!variable.isEmpty())
        candidatas << variable;
    const QString datos = QStandardPaths::writableLocation(QStandardPaths::AppDataLocation);
    if (!datos.isEmpty())
        candidatas << datos + QStringLiteral("/interfaz");
    const QString programa = QCoreApplication::applicationDirPath();
    candidatas << programa + QStringLiteral("/interfaz");
    for (const QString &c : candidatas)
        if (QFileInfo::exists(c + QStringLiteral("/ventana.ui")))
            return c;
    return QStringLiteral(":/interfaz");
}

QString estilo()
{
    QFile f(carpeta() + QStringLiteral("/estilo.qss"));
    if (!f.open(QIODevice::ReadOnly)) {
        QFile adentro(QStringLiteral(":/interfaz/estilo.qss"));
        return adentro.open(QIODevice::ReadOnly) ? QString::fromUtf8(adentro.readAll()) : QString();
    }
    return QString::fromUtf8(f.readAll());
}

QWidget *cargar(const QString &nombre, QWidget *padre)
{
    Cargador cargador;
    QFile archivo(carpeta() + QLatin1Char('/') + nombre);
    if (!archivo.open(QIODevice::ReadOnly))
        throw ErrorInterfaz(QStringLiteral("no se encontró %1").arg(archivo.fileName()));
    QWidget *ui = cargador.load(&archivo, padre);
    archivo.close();
    if (!ui)
        throw ErrorInterfaz(QStringLiteral("no se pudo leer %1: %2").arg(nombre, cargador.errorString()));
    ui->setProperty("archivo_ui", nombre);
    return ui;
}

QWidget *llenar(QWidget *contenedor, const QString &nombre)
{
    QWidget *ui = cargar(nombre, contenedor);
    const QSize tam = ui->size();
    auto *capa = new QVBoxLayout(contenedor);
    capa->setContentsMargins(0, 0, 0, 0);
    capa->addWidget(ui);
    if (!ui->windowTitle().isEmpty())
        contenedor->setWindowTitle(ui->windowTitle());
    if (qobject_cast<QDialog *>(contenedor))
        contenedor->resize(tam);
    return ui;
}

QStringList carpetasImagenes()
{
    QStringList carpetas;
#ifdef Q_OS_WIN
    for (const char *variable : {"ProgramW6432", "ProgramFiles", "ProgramFiles(x86)"}) {
        const QString base = qEnvironmentVariable(variable);
        if (!base.isEmpty())
            carpetas << QDir::fromNativeSeparators(base) + QStringLiteral("/D011/imagenes");
    }
    if (carpetas.isEmpty())
        carpetas << QStringLiteral("C:/Program Files/D011/imagenes");
#elif defined(Q_OS_MACOS)
    carpetas << QStringLiteral("/Library/Application Support/D011/imagenes");
#else
    carpetas << QStringLiteral("/usr/share/d011/imagenes") << QStringLiteral("/usr/local/share/d011/imagenes");
#endif
    carpetas << QCoreApplication::applicationDirPath() + QStringLiteral("/imagenes");
    carpetas << QStringLiteral(":/imagenes");
    carpetas.removeDuplicates();
    return carpetas;
}

QString buscarImagen(const QString &nombre)
{
    for (const QString &c : carpetasImagenes())
        for (const QString &extension : EXTENSIONES_IMAGEN) {
            const QString ruta = c + QLatin1Char('/') + nombre + extension;
            if (QFileInfo(ruta).isFile())
                return ruta;
        }
    return {};
}

}  // namespace interfaz
