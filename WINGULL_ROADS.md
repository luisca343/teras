# Wingull Roads en Teras

Teras conecta la sesión de Minecraft con SmartRotom, Immersive Vehicles y JourneyMap. Wingull Roads administra la red y los paneles de cada dimensión. La web administra la presentación y la navegación del teléfono.

| Función | Entrada en Teras | Contrato |
| --- | --- | --- |
| GPS y mapa de Gobierno | `client/roads/RoadNetwork` y `util/QueryHelper` | La consulta vacía y la edición con versión pasan por `RoadBridge.request` en Wingull Roads. El servidor de Roads valida permisos y conflictos. |
| Garaje del teléfono | `PantallaSmartRotom.openGarage` y `RoadPhone` | SmartRotom llama a `openGarage()` desde `mcefApi.ts`. El mensaje `OPEN_GARAGE` no recibe identidad ni coordenadas. |
| Titularidad y ubicación | `karts/vehicle/RoadGarageSync` y `RoadGarage` | La llave de IV identifica al dueño. El servidor envía `teras:owned_cars` solo al propietario conectado. |
| Navegación y marcas | `RoadGps`, `RoadNavigator`, `RoadParking` | El plugin de JourneyMap registra los consumidores de ruta y marcador cuando está disponible. |
| Adaptación de vehículos | `IvKartVehicleService` y los mixins opcionales de IV | La dirección y la corrección de posición se aplican en el cliente. La física sigue en IV. |

## Datos y compatibilidad

- El índice `data/teras_road_garage.dat` pertenece al mundo principal. Se actualiza cada segundo a partir de coches cargados y conserva la última posición en zonas descargadas. El cliente recibe hasta 80 ubicaciones. Ninguna consulta crea o retira vehículos.
- El historial del conductor en `teras/garage` pertenece al perfil local y se separa por servidor y UUID. Una marca local no acredita la propiedad. Quitar una marca deja intacta la entidad.
- En IV 25, la lectura del titular depende de `keyOwnerID` y el mixin de posición depende del primer límite de traslación de `moveVehicle`. Al cambiar IV hay que verificar estos puntos de integración.
- Con `carSpeedFactor` en 0,15, el ajuste heredado cambia el coeficiente de consumo de `oamp:enginecamarov8` de 1,40 a 0,94 al cargar el nivel. Afecta a cualquier vehículo con ese motor y debe coincidir entre cliente y servidor. El mod no cambia el multiplicador general. Revisar este ajuste antes de distribuir el conjunto en otros entornos.

## Verificación

Las pruebas de `RoadNavigatorTest` y `RoadGarageTest` cubren el cálculo de rutas y la persistencia del índice. Las pruebas de la red y de los paneles se ejecutan en Wingull Roads. Los contratos web se prueban en Boffmedia con `roadNetwork.test.ts` y `roadGuide.test.ts`. Las herramientas de captura, los perfiles de juego y sus registros quedan fuera de los tres proyectos.
