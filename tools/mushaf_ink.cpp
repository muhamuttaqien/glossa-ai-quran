// Deterministic 2600 px artwork pass. Called by build_original_png_all_pages.py.
// Link against libgd (the same FreeType renderer as quran.com-images), libpng and OpenCV.
#include <gd.h>
#include <png.h>
#include <opencv2/imgcodecs.hpp>
#include <opencv2/imgproc.hpp>
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <iostream>
#include <iomanip>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

using namespace cv;
using namespace std;

static void check(bool valid, const string& message) {
    if (!valid) throw runtime_error(message);
}

struct Glyph {
    int line, surah, ayah, x, right, y, bottom;
    string kind, font, code;
};

// Recover the exact silhouette of a glyph, including its antialiased edges.
// The SQL bounds use the default metrics, but Page.pm draws at 96 x 94 dpi.
static Mat silhouette(const Glyph& g, int size, Rect& region) {
    int r[8];
    string path = g.font, text = "&#" + g.code + ";";
    check(!gdImageStringFT(nullptr, r, 0, path.data(), size, 0, 0, 0, text.data()), "font metrics");
    check(g.right - g.x == r[2] - r[0] && g.bottom - g.y == r[1] - r[7], "font or bounds mismatch");
    int dx = g.x - r[0], dy = g.y - r[7];
    region = Rect(min(g.x, dx) - 64, g.y - 64,
                  max({g.right, g.x, dx}) - min(g.x, dx) + 128, g.bottom - g.y + 128);
    unique_ptr<gdImage, decltype(&gdImageDestroy)> img(gdImageCreate(region.width, region.height), gdImageDestroy);
    check(bool(img), "cannot allocate glyph");
    int white = gdImageColorAllocateAlpha(img.get(), 255, 255, 255, 127);
    int black = gdImageColorAllocate(img.get(), 0, 0, 0);
    gdImageColorTransparent(img.get(), white);
    gdImageAlphaBlending(img.get(), 1);
    gdFTStringExtra opt{};
    opt.flags = gdFTEX_RESOLUTION | gdFTEX_DISABLE_KERNING;
    opt.hdpi = 96;
    opt.vdpi = 94;
    check(!gdImageStringFTEx(img.get(), r, black, path.data(), size, 0, dx - region.x,
                             dy - region.y, text.data(), &opt), "glyph shape");
    Mat mask(region.size(), CV_8U);
    for (int y = 0; y < mask.rows; ++y)
        for (int x = 0; x < mask.cols; ++x)
            mask.at<uchar>(y, x) = 255 - (gdImageGetTrueColorPixel(img.get(), x, y) & 255);
    return mask;
}

static Point removeRing(Mat& ink, const Glyph& end, const vector<Glyph>& glyphs, int size) {
    Rect region;
    Mat glyph = silhouette(end, size, region);
    Mat components, stats, centroids;
    int n = connectedComponentsWithStats(glyph, components, stats, centroids);
    int ring = 0;
    for (int i = 1; i < n; ++i) {
        int w = stats.at<int>(i, CC_STAT_WIDTH), h = stats.at<int>(i, CC_STAT_HEIGHT);
        if (w >= 145 && w <= 215 && h >= 135 && h <= 190) {
            check(!ring, "ambiguous ring");
            ring = i;
        }
    }
    check(ring, "missing ring at " + to_string(end.surah) + ":" + to_string(end.ayah));
    Mat mask = components == ring;
    Rect box = boundingRect(mask);
    Rect area = box + region.tl();
    Mat crop = ink(area), outline = mask(box);
    check(!countNonZero((crop == 0) & outline), "ring not aligned with PNG");
    // A printed word can cross the outline. Exclude its pixels from the removal mask.
    for (auto& other : glyphs) {
        if (&other == &end) continue;
        Rect near(min(other.x, other.right) - 64, other.y - 64,
                  abs(other.x - other.right) + 128, other.bottom - other.y + 128);
        if ((near & area).empty()) continue;
        Rect location;
        Mat word = silhouette(other, size, location);
        Rect overlap = area & location;
        if (!overlap.empty())
            outline(overlap - area.tl()).setTo(0, word(overlap - location.tl()));
    }
    crop.setTo(0, outline);
    check(countNonZero(crop(Rect(area.width/4, area.height/4, area.width/2, area.height/2))) > 0,
          "no numeral after removing ring");
    return area.tl() + Point(area.width/2, area.height/2);
}

static Mat frameMask(const char* path) {
    Mat motif = imread(path, IMREAD_UNCHANGED);
    check(motif.channels() == 4 && motif.cols == 357, "unexpected floral mask");
    Mat frame(248, 2472, CV_8U, Scalar(255));
    frame(Rect(8, 8, frame.cols-16, frame.rows-16)).setTo(0);
    for (auto bounds : {Range(0,82), Range(272,357)}) {
        Mat alpha, large, ornament;
        extractChannel(motif.colRange(bounds), alpha, 3);
        int width = cvRound(bounds.size() * 248.0 / motif.rows);
        resize(alpha, large, Size(width*4, 248*4), 0, 0, INTER_LANCZOS4);
        threshold(large, large, 127, 255, THRESH_BINARY);
        resize(large, ornament, Size(width, 248), 0, 0, INTER_AREA);
        Mat side = frame(Rect(bounds.start ? frame.cols-width : 0, 0, width, 248));
        cv::max(side, ornament, side);
    }
    return frame;
}

static void titles(Mat& ink, Mat& red, const Mat& frame) {
    Mat labels, stats, centroids;
    int count = connectedComponentsWithStats(ink, labels, stats, centroids);
    for (int i = 1; i < count; ++i) {
        const int* s = stats.ptr<int>(i);
        if (s[2] < 2000) continue;
        check(s[0]==124 && s[2]==2347 && s[3]==284 && s[4]==191891, "unexpected frame");
        Rect box(0,s[1],ink.cols,s[3]);
        Mat original = ink(box);
        original.setTo(0, labels(box) == i);
        // The floral sides also contain disconnected decorative dots.
        Rect name = boundingRect(original.colRange(800,1800)) + Point(800,0);
        check(name.x > 840 && name.br().x < 1760 && name.y >= 6 && name.br().y <= 278,
              "title touches original frame");
        Mat text = original(name).clone();
        original.setTo(0);
        int cy = s[1]+142;
        text.copyTo(ink(Rect(1300-name.width/2, cy-name.height/2, name.width, name.height)));
        frame.copyTo(red(Rect(64,cy-124,2472,248)));
        cout << "title " << cy-124 << '\n';
    }
}

// Two palette ramps preserve transparent black ink and Glossa red in one PNG.
static void writePage(const char* path, const Mat& ink, const Mat& red) {
    FILE* file = fopen(path,"wb");
    check(file, "output file");
    png_structp png = png_create_write_struct(PNG_LIBPNG_VER_STRING, nullptr, nullptr, nullptr);
    auto info = png_create_info_struct(png);
    if (setjmp(png_jmpbuf(png))) throw runtime_error("PNG write failed");
    png_init_io(png,file);
    png_set_IHDR(png,info,ink.cols,ink.rows,8,PNG_COLOR_TYPE_PALETTE,PNG_INTERLACE_NONE,
                 PNG_COMPRESSION_TYPE_DEFAULT,PNG_FILTER_TYPE_DEFAULT);
    png_color colors[256]{};
    png_byte alpha[256]{};
    for(int i=0;i<128;++i) {
        colors[i+128]={239,77,77};
        alpha[i]=alpha[i+128]=i==127?255:i*2;
    }
    png_set_PLTE(png,info,colors,256);
    png_set_tRNS(png,info,alpha,256,nullptr);
    png_set_compression_level(png, 6);
    png_write_info(png,info);
    vector<uchar> row(ink.cols);
    for(int y=0;y<ink.rows;++y) {
        auto black = ink.ptr<uchar>(y), color = red.ptr<uchar>(y);
        for(int x=0;x<ink.cols;++x)
            row[x] = black[x] ? black[x]/2 : (color[x]>1 ? 128+color[x]/2 : 0);
        png_write_row(png,row.data());
    }
    png_write_end(png,info);
    png_destroy_write_struct(&png,&info);
    check(!fclose(file), "error closing PNG");
}

int main(int argc, char** argv) try {
    check(argc==5,"usage: mushaf_ink PAGE SOURCE_PNG MOTIF OUTPUT_PNG");
    setNumThreads(1);
    int page = stoi(argv[1]);
    vector<Glyph> glyphs;
    Glyph g;
    while (cin >> g.line >> g.surah >> g.ayah >> g.x >> g.right >> g.y >> g.bottom
               >> g.kind >> quoted(g.font) >> g.code) glyphs.push_back(g);
    check(cin.eof() && !glyphs.empty(), "invalid metadata");
    Mat ink = imread(argv[2], IMREAD_GRAYSCALE);
    check(ink.size()==Size(2600,4206),"unexpected PNG dimensions");
    bitwise_not(ink,ink);
    Mat red = Mat::zeros(ink.size(),CV_8U);
    titles(ink,red,frameMask(argv[3]));
    int radius = page<=2 ? 62 : 80;
    double stroke = page<=2 ? 6 : 8;
    Mat ring(2*radius+1, 2*radius+1, CV_8U);
    for(int y=-radius;y<=radius;++y) for(int x=-radius;x<=radius;++x) {
        double dist = abs(hypot(x,y) - (radius+0.5-stroke/2));
        ring.at<uchar>(y+radius,x+radius) = saturate_cast<uchar>(255*(stroke/2+0.5-dist));
    }
    const Mat outline = ring > 1;
    for(auto& end : glyphs) if(end.kind=="end") {
        Point center = removeRing(ink,end,glyphs,page==270?115:123);
        Rect box(center-Point(radius,radius),ring.size());
        // A neighboring accent can reach into the new circle. Use the closest
        // clear position within one stroke, keeping the radius and all ink.
        if (countNonZero(ink(box) & outline)) {
            int best = 65;
            Point shift;
            for (int y=-8; y<=8; ++y) for (int x=-8; x<=8; ++x) {
                const int cost = x*x + y*y;
                if (cost >= best) continue;
                Rect trial = box + Point(x,y);
                if (!countNonZero(ink(trial) & outline)) {
                    best = cost;
                    shift = Point(x,y);
                }
            }
            check(best <= 64, "no clear circle position");
            center += shift;
            box += shift;
        }
        check(!countNonZero(red(box)),"overlapping ornaments");
        ring.copyTo(red(box));
        cout << "end " << end.line << ' ' << end.surah << ' ' << end.ayah << ' '
             << center.x << ' ' << center.y << ' ' << radius << '\n';
    }
    writePage(argv[4],ink,red);
    return 0;
} catch (const exception& e) {
    cerr << e.what() << '\n';
    return 1;
}
