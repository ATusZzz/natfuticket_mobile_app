package vn.natfuticket.gate.feature.checkin

import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import vn.natfuticket.gate.R

class SquareCaptureActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        setContentView(R.layout.natfu_capture)
        return findViewById(R.id.zxing_barcode_scanner)
    }
}
