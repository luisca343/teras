package es.boffmedia.teras.karts.vehicle;

import java.util.UUID;

public record RoadDrive(UUID id, String model, int gear, long fuel, double damage, double x, double z, double kmh, double forwardX, double forwardZ) {}
