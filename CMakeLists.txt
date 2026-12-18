cmake_minimum_required(VERSION 3.21)
project(D011 VERSION 2.0.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_AUTOMOC ON)

find_package(Qt6 6.8 REQUIRED COMPONENTS Core Gui Widgets Multimedia UiTools)

# TagLib (título, artista, álbum, portada). En Linux, la del sistema; en Windows se compila acá mismo
# (estática: así no queda ninguna DLL de afuera que Smart App Control pueda frenar).
if(WIN32)
    include(FetchContent)
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
    set(BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(BUILD_BINDINGS OFF CACHE BOOL "" FORCE)
    set(WITH_ZLIB OFF CACHE BOOL "" FORCE)
    # Si está al lado (la VM compila sin internet), se usa ese; si no, se baja. La suma es la del release 2.3.2.
    set(D011_TAGLIB_URL https://github.com/taglib/taglib/releases/download/v2.3.2/taglib-2.3.2.tar.gz)
    if(EXISTS ${CMAKE_CURRENT_SOURCE_DIR}/windows/taglib-2.3.2.tar.gz)
        set(D011_TAGLIB_URL ${CMAKE_CURRENT_SOURCE_DIR}/windows/taglib-2.3.2.tar.gz)
    endif()
    FetchContent_Declare(taglib
        URL ${D011_TAGLIB_URL}
        URL_HASH SHA256=3ca2d8afaa7f1cf7f6ed10e511ebc368bfacd6dcaa3dbfa690b89e502e8963dc)
    FetchContent_MakeAvailable(taglib)
    set(D011_TAGLIB tag)
else()
    find_package(PkgConfig REQUIRED)
    pkg_check_modules(TAGLIB REQUIRED IMPORTED_TARGET taglib)
    set(D011_TAGLIB PkgConfig::TAGLIB)
endif()

# Lo que no es la ventana: se comparte con las pruebas
add_library(d011nucleo STATIC
    pc/biblioteca.cpp pc/biblioteca.h
    pc/etiquetas.cpp pc/etiquetas.h
    pc/controles.cpp pc/controles.h
    pc/interfaz.cpp pc/interfaz.h
    pc/introdoll.cpp pc/introdoll.h
    pc/dialogos.cpp pc/dialogos.h
    pc/ventana.cpp pc/ventana.h
    pc/colores.h)
target_include_directories(d011nucleo PUBLIC pc)
target_compile_definitions(d011nucleo PUBLIC D011_VERSION="${PROJECT_VERSION}")
target_link_libraries(d011nucleo PUBLIC Qt6::Widgets Qt6::Multimedia Qt6::UiTools ${D011_TAGLIB})
if(WIN32)
    target_include_directories(d011nucleo PUBLIC
        ${taglib_SOURCE_DIR}/taglib ${taglib_SOURCE_DIR}/taglib/toolkit ${taglib_BINARY_DIR}
        ${taglib_BINARY_DIR}/taglib)
    target_compile_definitions(d011nucleo PUBLIC TAGLIB_STATIC)
endif()

# La interfaz y las imágenes van también adentro del programa (si no se encuentran afuera, se usan estas)
file(GLOB D011_INTERFAZ RELATIVE ${CMAKE_CURRENT_SOURCE_DIR} interfaz/*.ui interfaz/estilo.qss)
qt_add_resources(d011nucleo recursos PREFIX / FILES ${D011_INTERFAZ}
    imagenes/portada.jpg imagenes/icono.png imagenes/fondo.jpg)

add_executable(d011 WIN32 pc/main.cpp)
target_link_libraries(d011 PRIVATE d011nucleo)
if(WIN32)
    target_sources(d011 PRIVATE pc/d011.rc)
    set_target_properties(d011 PROPERTIES OUTPUT_NAME D011)
endif()

include(CTest)
if(BUILD_TESTING)
    find_package(Qt6 REQUIRED COMPONENTS Test)
    add_executable(prueba_reproductor pruebas/prueba_reproductor.cpp)
    target_link_libraries(prueba_reproductor PRIVATE d011nucleo Qt6::Test)
    add_test(NAME prueba_reproductor COMMAND prueba_reproductor)
    set_tests_properties(prueba_reproductor PROPERTIES ENVIRONMENT "QT_QPA_PLATFORM=offscreen")
endif()

include(GNUInstallDirs)
install(TARGETS d011 RUNTIME DESTINATION ${CMAKE_INSTALL_BINDIR})
if(UNIX AND NOT APPLE)
    install(FILES imagenes/portada.jpg imagenes/icono.png imagenes/fondo.jpg
        DESTINATION ${CMAKE_INSTALL_DATADIR}/d011/imagenes)
    install(FILES packaging/d011.desktop DESTINATION ${CMAKE_INSTALL_DATADIR}/applications)
    install(FILES imagenes/icono.png DESTINATION ${CMAKE_INSTALL_DATADIR}/pixmaps RENAME d011.png)
endif()
