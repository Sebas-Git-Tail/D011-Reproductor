// La interfaz: los .ui (Qt Designer) y el estilo, en la carpeta «interfaz». Se cargan al abrir, así
// se pueden cambiar con Designer sin compilar. Se usa la primera carpeta que exista:
//   1. la de la variable D011_INTERFAZ
//   2. «interfaz» en la carpeta de datos del usuario (~/.local/share/D011 o %APPDATA%\D011)
//   3. «interfaz» al lado del programa (en Windows, C:\Program Files\D011\interfaz)
//   4. la que viene adentro del programa
// El código solo busca los widgets por su nombre (objectName) y los conecta.
#pragma once

#include <QPixmap>
#include <QString>
#include <QStringList>
#include <QWidget>

#include <stdexcept>

// Un .ui que no se pudo cargar o al que le falta un widget que usa el código
class ErrorInterfaz : public std::runtime_error {
public:
    explicit ErrorInterfaz(const QString &mensaje) : std::runtime_error(mensaje.toStdString()) {}
    QString mensaje() const { return QString::fromStdString(what()); }
};

namespace interfaz {

QString carpeta();
QString estilo();

// Crea los widgets de interfaz/<nombre> y devuelve el de más arriba
QWidget *cargar(const QString &nombre, QWidget *padre = nullptr);
// Carga el .ui y lo pone ocupando todo contenedor (que toma su título y, si es un diálogo, su tamaño)
QWidget *llenar(QWidget *contenedor, const QString &nombre);

// El widget con ese objectName dentro del .ui; si alguien lo borró o renombró en Designer, lo dice claro
template <typename T = QWidget>
T *hijo(QWidget *ui, const QString &nombre)
{
    T *widget = ui->findChild<T *>(nombre);
    if (!widget) {
        throw ErrorInterfaz(QStringLiteral("falta el widget «%1» (%2) en interfaz/%3")
                                .arg(nombre, QString::fromLatin1(T::staticMetaObject.className()),
                                     ui->property("archivo_ui").toString()));
    }
    return widget;
}

// Las imágenes (portada, icono, fondo), en .png, .jpg, .jpeg o .webp. Se usa la primera carpeta donde
// estén: la del sistema (C:\Program Files\D011\imagenes, /usr/share/d011/imagenes), al lado del
// programa, y por último las que vienen adentro del programa.
QStringList carpetasImagenes();
QString buscarImagen(const QString &nombre);

}  // namespace interfaz
