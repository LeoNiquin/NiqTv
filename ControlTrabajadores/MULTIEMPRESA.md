# Configuración multiempresa de Control de trabajadores

Esta rama separa los tareos por empresa. Cada cuenta administradora es propietaria de un espacio y sus trabajadores solo pueden consultar ese espacio.

## 1. Aplicar la estructura en Supabase

1. Abre el proyecto de Supabase.
2. Entra en **SQL Editor** y crea una consulta nueva.
3. Abre este archivo del repositorio: `ControlTrabajadores/supabase/multiempresa_schema.sql`.
4. Copia todo su contenido, pégalo en SQL Editor y pulsa **Run / Ejecutar**.
5. Espera el mensaje de éxito.

El script conserva la tabla antigua, restringe su lectura al administrador original y crea las tablas y políticas RLS por empresa. No borres las tablas antiguas manualmente.

> Ejecuta este script después de haber creado la tabla antigua con `consulta_schema.sql`. El script multiempresa es idempotente para volver a aplicar sus políticas.

## 2. Tu empresa (administrador original)

1. Abre la aplicación principal **Control de trabajadores**.
2. En Sincronización, inicia sesión con tu cuenta administradora actual.
3. La primera publicación crea tu empresa privada y migra el tareo publicado antiguo si existe.
4. En la pantalla aparecerá tu **código de empresa**. Compártelo solo con tus trabajadores.

Tus trabajadores abren **Consulta de tareos**, crean su usuario y contraseña e ingresan ese código. Solo podrán leer los tareos de tu empresa.

## 3. Crear la empresa de José

1. En la aplicación principal, abre **Conectar / publicar tareos**.
2. Escribe un usuario nuevo, por ejemplo `jose`, y una contraseña para José.
3. Pulsa **Crear cuenta admin**. Si la cuenta ya existe, usa **Iniciar conexión**.
4. La primera publicación crea el espacio privado de José y muestra su propio código.
5. José comparte ese código con sus trabajadores; ellos se registran en la aplicación **Consulta de tareos**.

José no puede consultar tus registros, y tus trabajadores no pueden consultar los de José. Cada empresa tiene un identificador distinto y las políticas RLS de Supabase verifican la pertenencia en el servidor.

## 4. Reglas de acceso

- Administrador: publica y actualiza únicamente los tareos de su empresa desde la aplicación principal.
- Trabajador: solo lectura en la aplicación Consulta; puede buscar, filtrar y exportar.
- Una cuenta de trabajador queda vinculada a una sola empresa. Si alguien trabaja para dos administradores, debe usar cuentas distintas.
- No compartas el código de empresa fuera del personal correspondiente.

## 5. Comprobación antes de distribuir

Prueba con dos administradores y dos cuentas de trabajador:
- La cuenta de tu trabajador debe ver tus trabajadores y tareos.
- La cuenta del trabajador de José debe ver solo los de José.
- Al cerrar sesión y entrar con la otra cuenta, la información debe cambiar al espacio correspondiente.

La separación se aplica en Supabase con Row Level Security; no depende solo de filtros de pantalla.
