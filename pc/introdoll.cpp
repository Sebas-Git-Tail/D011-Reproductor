#include "introdoll.h"

#include "colores.h"
#include "interfaz.h"

#include <QKeyEvent>
#include <QLabel>
#include <QLayout>
#include <QPainter>
#include <QPainterPath>
#include <QPushButton>

IntroDoll::IntroDoll(QWidget *ventana, const QList<PasoIntro> &pasos_, const QPixmap &avatar,
                     std::function<void()> alTerminar)
    : QWidget(ventana), pasos(pasos_), ventana_(ventana), alTerminar_(std::move(alTerminar))
{
    setFocusPolicy(Qt::StrongFocus);
    setCursor(Qt::ArrowCursor);

    // La tarjeta de Doll (interfaz/intro.ui): su ancho en Designer es el que usa al ubicarse
    tarjeta = interfaz::cargar(QStringLiteral("intro.ui"), this);
    anchoTarjeta_ = tarjeta->width();
    avatar_ = interfaz::hijo<QLabel>(tarjeta, QStringLiteral("introAvatar"));
    if (!avatar.isNull()) {
        const int lado = avatar_->width() - 2;
        avatar_->setPixmap(avatar.scaled(lado, lado, Qt::KeepAspectRatio, Qt::SmoothTransformation));
    } else {
        avatar_->setText(QStringLiteral("D011"));
    }
    etiquetaPaso_ = interfaz::hijo<QLabel>(tarjeta, QStringLiteral("introPaso"));
    texto = interfaz::hijo<QLabel>(tarjeta, QStringLiteral("introTexto"));
    botonSaltar_ = interfaz::hijo<QPushButton>(tarjeta, QStringLiteral("introSaltar"));
    botonAtras_ = interfaz::hijo<QPushButton>(tarjeta, QStringLiteral("introAtras"));
    botonSiguiente_ = interfaz::hijo<QPushButton>(tarjeta, QStringLiteral("introSiguiente"));
    connect(botonSaltar_, &QPushButton::clicked, this, &IntroDoll::terminar);
    connect(botonAtras_, &QPushButton::clicked, this, [this] { ir(paso - 1); });
    connect(botonSiguiente_, &QPushButton::clicked, this, &IntroDoll::siguiente);
    textoSiguiente_ = botonSiguiente_->text();

    maquina_.setInterval(14);
    connect(&maquina_, &QTimer::timeout, this, &IntroDoll::escribir);
    ventana->installEventFilter(this);
    setGeometry(ventana->rect());
}

// ------------------------------------------------------------------------------ pasos

void IntroDoll::empezar()
{
    show();
    raise();
    setFocus();
    ir(0);
}

void IntroDoll::ir(int nuevo)
{
    if (nuevo < 0 || nuevo >= pasos.size())
        return;
    paso = nuevo;
    textoCompleto_ = pasos[paso].texto;
    etiquetaPaso_->setText(QStringLiteral("ПОМОЩЬ · %1/%2")
                               .arg(paso + 1, 2, 10, QLatin1Char('0'))
                               .arg(pasos.size(), 2, 10, QLatin1Char('0')));
    botonAtras_->setVisible(paso > 0);   // desactivado se veía igual que activo
    botonSiguiente_->setText(paso == pasos.size() - 1 ? QStringLiteral("ENTENDIDO") : textoSiguiente_);
    letras_ = 0;
    acomodar();
    texto->setText(QString());
    maquina_.start();
}

void IntroDoll::siguiente()
{
    if (letras_ < textoCompleto_.size())   // primero termina de escribir
        completar();
    else if (paso < pasos.size() - 1)
        ir(paso + 1);
    else
        terminar();
}

void IntroDoll::terminar()
{
    maquina_.stop();
    ventana_->removeEventFilter(this);
    hide();
    deleteLater();
    if (alTerminar_)
        alTerminar_();
}

void IntroDoll::escribir()
{
    letras_ = qMin(int(textoCompleto_.size()), letras_ + 2);
    texto->setText(textoCompleto_.left(letras_));
    if (letras_ >= textoCompleto_.size())
        maquina_.stop();
}

void IntroDoll::completar()
{
    letras_ = int(textoCompleto_.size());
    texto->setText(textoCompleto_);
    maquina_.stop();
}

// ------------------------------------------------------------------ dónde va cada cosa

std::optional<QRect> IntroDoll::zona() const
{
    if (paso < 0)
        return std::nullopt;
    QRect rect;
    for (QWidget *w : pasos[paso].widgets)
        if (w->isVisible())
            rect = rect.united(QRect(w->mapTo(ventana_, QPoint(0, 0)), w->size()));
    if (rect.isNull())
        return std::nullopt;
    return rect.adjusted(-MARGEN, -MARGEN, MARGEN, MARGEN);
}

// Ubica la tarjeta debajo de la zona si entra; si no, arriba; si no, en el medio
void IntroDoll::acomodar()
{
    setGeometry(ventana_->rect());
    const int ancho = qMin(anchoTarjeta_, width() - 24);
    // El alto, con el texto entero (así no salta mientras se escribe)
    texto->setText(textoCompleto_);
    int alto = tarjeta->layout() ? tarjeta->layout()->heightForWidth(ancho) : -1;
    if (alto <= 0)
        alto = tarjeta->sizeHint().height();
    texto->setText(textoCompleto_.left(letras_));
    tarjeta->setFixedSize(ancho, alto);
    const auto z = zona();
    const int separacion = 12;
    int x, y;
    if (!z) {
        x = (width() - ancho) / 2;
        y = (height() - alto) / 2;
    } else {
        x = qMax(12, qMin(z->center().x() - ancho / 2, width() - ancho - 12));
        if (z->bottom() + separacion + alto <= height() - 8)
            y = z->bottom() + separacion;
        else if (z->top() - separacion - alto >= 8)
            y = z->top() - separacion - alto;
        else   // la zona es muy alta (el panel): la tarjeta va encima, abajo de todo
            y = height() - alto - 12;
    }
    y = qMax(8, y);   // en una ventana muy baja, que al menos se vea el principio
    tarjeta->move(x, y);
    update();
}

bool IntroDoll::eventFilter(QObject *objeto, QEvent *evento)
{
    if (objeto == ventana_ && evento->type() == QEvent::Resize && paso >= 0)
        acomodar();
    return false;
}

void IntroDoll::paintEvent(QPaintEvent *)
{
    QPainter pintor(this);
    pintor.setRenderHint(QPainter::Antialiasing);
    QPainterPath velo;
    velo.addRect(QRectF(rect()));
    const auto z = zona();
    if (z) {
        QPainterPath hueco;
        hueco.addRect(QRectF(*z));
        velo = velo.subtracted(hueco);
    }
    pintor.fillPath(velo, QColor(0, 0, 0, 200));
    if (z) {
        pintor.setPen(QPen(QColor(colores::ROJO), 2));
        pintor.drawRect(*z);
    }
}

// ------------------------------------------------------------------- mouse y teclado

void IntroDoll::mousePressEvent(QMouseEvent *evento)
{
    evento->accept();   // que no llegue a lo de abajo
}

void IntroDoll::mouseReleaseEvent(QMouseEvent *evento)
{
    evento->accept();
    if (evento->button() == Qt::LeftButton)
        siguiente();
}

void IntroDoll::wheelEvent(QWheelEvent *evento)
{
    evento->accept();
}

bool IntroDoll::event(QEvent *evento)
{
    // Los atajos de la ventana (Espacio, ←, →, Esc…) no deben actuar mientras se ve la introducción
    if (evento->type() == QEvent::ShortcutOverride) {
        evento->accept();
        return true;
    }
    return QWidget::event(evento);
}

void IntroDoll::keyPressEvent(QKeyEvent *evento)
{
    switch (evento->key()) {
    case Qt::Key_Return:
    case Qt::Key_Enter:
    case Qt::Key_Space:
    case Qt::Key_Right:
        siguiente();
        break;
    case Qt::Key_Left:
    case Qt::Key_Backspace:
        ir(paso - 1);
        break;
    case Qt::Key_Escape:
        terminar();
        break;
    default:
        break;
    }
    evento->accept();
}
