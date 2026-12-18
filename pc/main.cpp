// D011: reproductor de música con la estética de Doll (Murder Drones). Versión de PC (Windows y Linux).
#include "interfaz.h"
#include "ventana.h"

#include <QApplication>
#include <QFileInfo>
#include <QFont>
#include <QMessageBox>
#include <QTimer>

#ifdef Q_OS_WIN
#include <shobjidl.h>
#endif

int main(int argc, char *argv[])
{
#ifdef Q_OS_WIN
    // Para que la barra de tareas agrupe las ventanas con el ícono propio
    SetCurrentProcessExplicitAppUserModelID(L"D011.Reproductor");
#endif
    QApplication app(argc, argv);
    app.setApplicationName(QStringLiteral("D011"));
    app.setApplicationVersion(QString::fromLatin1(VERSION_D011));
    app.setDesktopFileName(QStringLiteral("d011"));
    QFont fuente;
    fuente.setFamilies({QStringLiteral("Consolas"), QStringLiteral("DejaVu Sans Mono"), QStringLiteral("Liberation Mono"),
                        QStringLiteral("Noto Sans Mono")});
    fuente.setStyleHint(QFont::Monospace);
    fuente.setPointSize(10);
    app.setFont(fuente);
    app.setStyleSheet(interfaz::estilo());

    try {
        Ventana ventana;
        ventana.show();
        // Archivos o carpetas pasados al abrir («Abrir con», o d011 tema.mp3 carpeta/); si no hay, la lista de la
        // última vez
        QStringList rutas;
        for (const QString &a : app.arguments().mid(1))
            if (QFileInfo::exists(a))
                rutas.append(a);
        if (!rutas.isEmpty())
            ventana.cargarRutas(rutas);
        else
            ventana.restaurarLista();
        // La primera vez (también al actualizar desde una versión sin introducción), Doll explica los botones
        if (ventana.introPendiente())
            QTimer::singleShot(300, &ventana, &Ventana::mostrarIntro);
        return app.exec();
    } catch (const ErrorInterfaz &e) {
        QMessageBox::critical(nullptr, QStringLiteral("D011 — ОШИБКА"),
                              QStringLiteral("No se pudo armar la ventana:\n%1\n\nCarpeta de la interfaz: %2")
                                  .arg(e.mensaje(), interfaz::carpeta()));
        return 1;
    }
}
