// Los diálogos de la lista negra: ocultar una carpeta y volver a mostrar las ocultas.
#pragma once

#include <QDialog>
#include <QList>
#include <QPair>
#include <QString>

#include <functional>

class QButtonGroup;
class QListWidget;

// Elegir qué nivel ocultar: la carpeta o alguna de las que la contienen (con sus subcarpetas)
class DialogoOcultar : public QDialog {
    Q_OBJECT
public:
    // opciones: (ruta, cómo se muestra)
    DialogoOcultar(QWidget *padre, const QList<QPair<QString, QString>> &opciones);
    QString elegida() const;

private:
    QList<QPair<QString, QString>> opciones_;
    QButtonGroup *grupo_;
};

// La lista negra, para volver a mostrar carpetas
class DialogoOcultas : public QDialog {
    Q_OBJECT
public:
    // ocultas: (ruta, cómo se muestra); mostrar: vuelve a mostrar una carpeta
    DialogoOcultas(QWidget *padre, std::function<QList<QPair<QString, QString>>()> ocultas,
                   std::function<void(const QString &)> mostrar);

private:
    void llenar();
    void mostrarElegidas();

    std::function<QList<QPair<QString, QString>>()> ocultas_;
    std::function<void(const QString &)> mostrar_;
    QListWidget *lista_;
};
