#include "dialogos.h"

#include "interfaz.h"

#include <QButtonGroup>
#include <QLayout>
#include <QListWidget>
#include <QPushButton>
#include <QRadioButton>

DialogoOcultar::DialogoOcultar(QWidget *padre, const QList<QPair<QString, QString>> &opciones)
    : QDialog(padre), opciones_(opciones), grupo_(new QButtonGroup(this))
{
    QWidget *ui = interfaz::llenar(this, QStringLiteral("ocultar.ui"));
    QLayout *capa = interfaz::hijo(ui, QStringLiteral("opciones"))->layout();
    for (int i = 0; i < opciones.size(); ++i) {
        auto *boton = new QRadioButton(opciones[i].second);
        boton->setChecked(i == 0);
        grupo_->addButton(boton, i);
        if (capa)
            capa->addWidget(boton);
    }
    connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("botonOcultar")), &QPushButton::clicked, this,
            &QDialog::accept);
    connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("botonCancelar")), &QPushButton::clicked, this,
            &QDialog::reject);
}

QString DialogoOcultar::elegida() const
{
    return opciones_.value(qMax(0, grupo_->checkedId())).first;
}

DialogoOcultas::DialogoOcultas(QWidget *padre, std::function<QList<QPair<QString, QString>>()> ocultas,
                               std::function<void(const QString &)> mostrar)
    : QDialog(padre), ocultas_(std::move(ocultas)), mostrar_(std::move(mostrar))
{
    QWidget *ui = interfaz::llenar(this, QStringLiteral("ocultas.ui"));
    lista_ = interfaz::hijo<QListWidget>(ui, QStringLiteral("listaOcultas"));
    connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("botonMostrar")), &QPushButton::clicked, this,
            &DialogoOcultas::mostrarElegidas);
    connect(interfaz::hijo<QPushButton>(ui, QStringLiteral("botonCerrar")), &QPushButton::clicked, this,
            &QDialog::accept);
    llenar();
}

void DialogoOcultas::llenar()
{
    lista_->clear();
    const auto ocultas = ocultas_();
    for (const auto &[ruta, visible] : ocultas) {
        auto *item = new QListWidgetItem(visible);
        item->setData(Qt::UserRole, ruta);
        item->setToolTip(ruta);
        lista_->addItem(item);
    }
    if (ocultas.isEmpty())
        lista_->addItem(QStringLiteral("(ninguna: para ocultar una, clic derecho en una canción o una carpeta)"));
}

void DialogoOcultas::mostrarElegidas()
{
    for (QListWidgetItem *item : lista_->selectedItems()) {
        const QString ruta = item->data(Qt::UserRole).toString();
        if (!ruta.isEmpty())
            mostrar_(ruta);
    }
    llenar();
}
