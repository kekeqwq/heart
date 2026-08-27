# SPDX-License-Identifier: GPL-3.0-or-later
{
  description = "Heart — tiny e-ink floating navbar";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable-small";

  outputs = { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = import nixpkgs {
        inherit system;
        config = {
          allowUnfree = true;
          android_sdk.accept_license = true;
        };
      };
      android = pkgs.androidenv.composeAndroidPackages {
        buildToolsVersions = [ "34.0.0" ];
        platformVersions = [ "34" ];
        includeEmulator = false;
        includeNDK = false;
        includeCmake = false;
        includeSources = false;
        includeSystemImages = false;
      };
      sdk = "${android.androidsdk}/libexec/android-sdk";
      buildTools = "${sdk}/build-tools/34.0.0";
      androidJar = "${sdk}/platforms/android-34/android.jar";
      heart = pkgs.stdenvNoCC.mkDerivation {
        pname = "heart";
        version = "1.4";
        src = pkgs.lib.cleanSourceWith {
          src = ./.;
          filter = path: type:
            let b = baseNameOf path;
            in b != "build"
            && b != "result"
            && b != ".git"
            && !(pkgs.lib.hasSuffix ".keystore" b)
            && !(pkgs.lib.hasSuffix ".apk" b)
            && !(pkgs.lib.hasSuffix ".idsig" b);
        };
        nativeBuildInputs = [
          pkgs.jdk17
          pkgs.gnumake
          pkgs.findutils
        ];
        ANDROID_HOME = sdk;
        ANDROID_SDK_ROOT = sdk;
        ANDROID_BUILD_TOOLS = buildTools;
        ANDROID_JAR = androidJar;
        dontConfigure = true;
        dontPatchELF = true;
        dontStrip = true;
        dontUpdateAutotoolsGnuConfigScripts = true;
        buildPhase = ''
          runHook preBuild
          export PATH="${buildTools}:$PATH"
          export LD_LIBRARY_PATH="${buildTools}/lib64''${LD_LIBRARY_PATH:+:}$LD_LIBRARY_PATH"
          make apk
          runHook postBuild
        '';
        installPhase = ''
          mkdir -p $out
          cp build/Heart.apk $out/Heart.apk
        '';
        meta = {
          description = "uid-0 floating navbar for e-ink Android 11";
          license = pkgs.lib.licenses.gpl3Plus;
          platforms = [ system ];
        };
      };
    in {
      packages.${system} = {
        inherit heart;
        default = heart;
      };
      devShells.${system} = {
        default = pkgs.mkShell {
          packages = [
            pkgs.jdk17
            pkgs.gnumake
            pkgs.findutils
            pkgs.android-tools
            android.androidsdk
          ];
          ANDROID_HOME = sdk;
          ANDROID_SDK_ROOT = sdk;
          ANDROID_BUILD_TOOLS = buildTools;
          ANDROID_JAR = androidJar;
          shellHook = ''
            export PATH="${buildTools}:$PATH"
            export LD_LIBRARY_PATH="${buildTools}/lib64''${LD_LIBRARY_PATH:+:}$LD_LIBRARY_PATH"
            echo "Heart 1.4  GPL-3.0-or-later"
            echo "  make apk       -> build/Heart.apk"
            echo "  nix build      -> result/Heart.apk"
          '';
        };
      };
    };
}
