import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

import '../../core/format.dart';
import '../../core/strings.dart';
import '../../models/models.dart';

/// Outlets as markers on a Google map. Tapping a marker shows the outlet below the map with its actions.
class OutletsMap extends StatefulWidget {
  const OutletsMap({
    super.key,
    required this.outlets,
    required this.selectedId,
    required this.selecting,
    required this.onDirections,
    required this.onChoose,
  });

  final List<Outlet> outlets;
  final String? selectedId;
  final bool selecting;
  final void Function(Outlet outlet) onDirections;
  final void Function(Outlet outlet) onChoose;

  @override
  State<OutletsMap> createState() => _OutletsMapState();
}

class _OutletsMapState extends State<OutletsMap> {
  GoogleMapController? _controller;
  Outlet? _focused;

  @override
  void initState() {
    super.initState();
    _focused = widget.outlets.where((o) => o.id == widget.selectedId).firstOrNull;
  }

  @override
  void dispose() {
    _controller?.dispose();
    super.dispose();
  }

  LatLng _position(Outlet outlet) => LatLng(outlet.latitude, outlet.longitude);

  /// Zooms to show every outlet. With a single outlet, or all at one spot, a plain zoom is used instead.
  Future<void> _fit() async {
    final controller = _controller;
    final outlets = widget.outlets;
    if (controller == null || outlets.isEmpty) return;
    final lats = outlets.map((o) => o.latitude);
    final lngs = outlets.map((o) => o.longitude);
    final south = lats.reduce((a, b) => a < b ? a : b);
    final north = lats.reduce((a, b) => a > b ? a : b);
    final west = lngs.reduce((a, b) => a < b ? a : b);
    final east = lngs.reduce((a, b) => a > b ? a : b);
    if (south == north && west == east) {
      await controller.animateCamera(CameraUpdate.newLatLngZoom(LatLng(south, west), 15));
      return;
    }
    await controller.animateCamera(CameraUpdate.newLatLngBounds(
      LatLngBounds(southwest: LatLng(south, west), northeast: LatLng(north, east)),
      64,
    ));
  }

  @override
  Widget build(BuildContext context) {
    final first = widget.outlets.first;
    final markers = {
      for (final outlet in widget.outlets)
        Marker(
          markerId: MarkerId(outlet.id),
          position: _position(outlet),
          infoWindow: InfoWindow(title: outlet.name),
          icon: BitmapDescriptor.defaultMarkerWithHue(
            outlet.id == widget.selectedId ? BitmapDescriptor.hueGreen : BitmapDescriptor.hueRed,
          ),
          onTap: () => setState(() => _focused = outlet),
        ),
    };
    final focused = _focused;
    return Column(
      children: [
        Expanded(
          child: GoogleMap(
            initialCameraPosition: CameraPosition(target: _position(focused ?? first), zoom: 13),
            markers: markers,
            myLocationButtonEnabled: false,
            mapToolbarEnabled: false,
            zoomControlsEnabled: false,
            onMapCreated: (controller) {
              _controller = controller;
              if (focused == null) _fit();
            },
            onTap: (_) => setState(() => _focused = null),
          ),
        ),
        if (focused != null)
          Material(
            elevation: 8,
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Expanded(child: Text(focused.name, style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700))),
                      if (focused.distanceKm != null) Text(distanceLabel(focused.distanceKm), style: const TextStyle(fontWeight: FontWeight.w600)),
                    ],
                  ),
                  const SizedBox(height: 4),
                  Text(focused.address),
                  if (focused.hoursText.isNotEmpty) Text(focused.hoursText),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      OutlinedButton.icon(
                        onPressed: () => widget.onDirections(focused),
                        icon: const Icon(Icons.directions_outlined),
                        label: Text(context.t('directions')),
                      ),
                      if (widget.selecting) ...[
                        const SizedBox(width: 12),
                        Expanded(
                          child: FilledButton(onPressed: () => widget.onChoose(focused), child: Text(context.t('choose'))),
                        ),
                      ],
                    ],
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}
