#include "controles.h"

#include "colores.h"

#include <QAudioBuffer>
#include <QMouseEvent>
#include <QPainter>
#include <QStyle>

#include <algorithm>
#include <cmath>
#include <cstring>

BarraTiempo::BarraTiempo(QWidget *padre) : QSlider(Qt::Horizontal, padre)
{
    setFocusPolicy(Qt::NoFocus);
    setCursor(Qt::PointingHandCursor);
    setRange(0, 0);
}

void BarraTiempo::mousePressEvent(QMouseEvent *evento)
{
    if (evento->button() == Qt::LeftButton && maximum() > 0) {
        // El control queda debajo del mouse y se puede arrastrar
        setValue(QStyle::sliderValueFromPosition(minimum(), maximum(), int(evento->position().x()), width()));
    }
    QSlider::mousePressEvent(evento);
}

Visualizador::Visualizador(QWidget *padre) : QWidget(padre)
{
    setFixedHeight(30);
    setSizePolicy(QSizePolicy::Expanding, QSizePolicy::Fixed);
    constexpr double pi = 3.14159265358979323846;
    const int n = MUESTRAS;
    for (int i = 0; i < n; ++i)
        ventana_[i] = 0.5 - 0.5 * std::cos(2 * pi * i / (n - 1));
    // 60 Hz a 10 kHz en escala logarítmica, como se escucha
    for (int i = 0; i < BANDAS; ++i) {
        const double f = 60 * std::pow(10000.0 / 60, double(i) / (BANDAS - 1));
        coeficientes_[i] = 2 * std::cos(2 * pi * f / FRECUENCIA);
    }
    referencia_ = std::pow(n / 4.0 * 32768, 2);   // senoidal a todo volumen con ventana de Hann
    reloj_.setInterval(33);
    connect(&reloj_, &QTimer::timeout, this, &Visualizador::tic);
    reloj_.start();
}

QAudioFormat Visualizador::formato()
{
    QAudioFormat f;
    f.setSampleRate(FRECUENCIA);
    f.setChannelCount(1);
    f.setSampleFormat(QAudioFormat::Int16);
    return f;
}

void Visualizador::recibir(const QAudioBuffer &buffer)
{
    if (!buffer.isValid() || buffer.format().sampleFormat() != QAudioFormat::Int16)
        return;
    const qsizetype cantidad = buffer.sampleCount();   // mono: una muestra por cuadro
    if (cantidad <= 0)                                  // al terminar un tema llegan bloques vacíos
        return;
    const qint16 *datos = buffer.constData<qint16>();
    if (cantidad >= MUESTRAS) {
        std::memcpy(muestras_.data(), datos + (cantidad - MUESTRAS), sizeof(qint16) * MUESTRAS);
    } else {
        const int resto = MUESTRAS - int(cantidad);
        std::memmove(muestras_.data(), muestras_.data() + cantidad, sizeof(qint16) * resto);
        std::memcpy(muestras_.data() + resto, datos, sizeof(qint16) * cantidad);
    }
    datosNuevos_ = true;
}

QList<double> Visualizador::niveles() const
{
    return QList<double>(niveles_.begin(), niveles_.end());
}

std::array<double, Visualizador::BANDAS> Visualizador::analizar() const
{
    std::array<double, MUESTRAS> x{};
    for (int i = 0; i < MUESTRAS; ++i)
        x[i] = muestras_[i] * ventana_[i];
    std::array<double, BANDAS> resultado{};
    for (int b = 0; b < BANDAS; ++b) {
        const double c = coeficientes_[b];
        double s1 = 0, s2 = 0;
        for (double valor : x) {
            const double s = valor + c * s1 - s2;
            s2 = s1;
            s1 = s;
        }
        const double potencia = s1 * s1 + s2 * s2 - c * s1 * s2;
        const double decibeles = 10 * std::log10(potencia / referencia_ + 1e-12);
        resultado[b] = std::clamp((decibeles + 60) / 60, 0.0, 1.0);   // de -60 dB a 0 dB
    }
    return resultado;
}

void Visualizador::tic()
{
    if (!activo_) {
        objetivo_.fill(0);
    } else if (datosNuevos_) {
        datosNuevos_ = false;
        objetivo_ = analizar();
    }
    bool cambio = false;
    for (int i = 0; i < BANDAS; ++i) {
        const double nivel = niveles_[i];
        const double objetivo = objetivo_[i];
        const double nuevo = objetivo > nivel ? objetivo : std::max(objetivo, nivel - 0.05);   // sube de golpe, baja despacio
        const double pico = std::max(nuevo, picos_[i] - 0.015);
        if (nuevo != nivel || pico != picos_[i])
            cambio = true;
        niveles_[i] = nuevo;
        picos_[i] = pico;
    }
    if (cambio)
        update();
}

void Visualizador::paintEvent(QPaintEvent *)
{
    QPainter pintor(this);
    pintor.fillRect(rect(), QColor(QStringLiteral("#050002")));
    const int n = BANDAS;
    const int separacion = 3;
    const double ancho = std::max(2.0, double(width() - 12 - separacion * (n - 1)) / n);
    const int alto = height() - 4;
    for (int i = 0; i < n; ++i) {
        const double x = 6 + i * (ancho + separacion);
        const int h = int(std::lround(niveles_[i] * alto));
        if (h > 0) {
            QColor color(colores::ROJO);
            color.setAlpha(110 + int(std::lround(145 * niveles_[i])));
            pintor.fillRect(int(std::lround(x)), height() - 2 - h, int(std::lround(ancho)), h, color);
        }
        if (picos_[i] > 0.02) {
            const int y = height() - 2 - int(std::lround(picos_[i] * alto));
            pintor.fillRect(int(std::lround(x)), y, int(std::lround(ancho)), 2, QColor(QStringLiteral("#ff8899")));
        }
    }
}
