import 'package:flutter/material.dart';

void main() => runApp(const AloneApp());

class AloneApp extends StatelessWidget {
  const AloneApp({super.key});
  @override
  Widget build(BuildContext context) => const MaterialApp(home: Scaffold(body: Center(child: Text('ALONE Flutter App'))));
}
