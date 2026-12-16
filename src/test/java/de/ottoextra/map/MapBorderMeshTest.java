package de.ottoextra.map;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MapBorderMeshTest {
    @Test void clipsBothDirectionsBeforeEmittingDashesAndDropsInvisibleEdges() {
        var mesh = new MapBorderMesh();
        var view = new XaeroMapBridge.View(0, 0, 1, 100, 100);
        for (int sign : new int[]{-1, 1}) {
            mesh.update(List.of(new BorderSegment(-1000000 * sign, 0, 1000000 * sign, 0, List.of()),
                    new BorderSegment(0, -1000000 * sign, 0, 1000000 * sign, List.of()),
                    new BorderSegment(90, 90, 1000, 1000, List.of()),
                    new BorderSegment(0, 0, 0, 0, List.of())), view, 1, 6, 4);
            assertEquals(24, mesh.quadCount()); // Two 116px lines, one dash per 10px.
        }
    }

    @Test void zoomPanAndStyleInvalidateTheGeometry() {
        var mesh = new MapBorderMesh();
        var view = new XaeroMapBridge.View(0, 0, 1, 100, 100);
        var edges = List.of(new BorderSegment(0, 0, 30, 40, List.of()));
        mesh.update(edges, view, 1, 6, 4);
        assertEquals(5, mesh.quadCount());
        mesh.update(edges, view, 1, 6, 0);
        assertEquals(1, mesh.quadCount());
        mesh.update(edges, new XaeroMapBridge.View(0, 0, .5, 100, 100), 1, 6, 4);
        assertEquals(3, mesh.quadCount());
        mesh.update(edges, new XaeroMapBridge.View(1000, 0, .5, 100, 100), 1, 6, 4);
        assertEquals(0, mesh.quadCount());
    }
}
